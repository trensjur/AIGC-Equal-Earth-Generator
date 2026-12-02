package com.aigcs.e2generator.world;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.aigcs.e2generator.Config;
import com.aigcs.e2generator.api.event.PolarPushbackEvent;
import com.aigcs.e2generator.api.event.SeamWrapEvent;
import com.aigcs.e2generator.command.PlanetInfo;
import com.aigcs.e2generator.command.SphereCommand;
import com.aigcs.e2generator.core.WorldShape;
import com.aigcs.e2generator.network.NetworkHandler;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 服务端运行时事件：维度挂载、接缝包裹、经纬度同步、命令注册。
 */
public final class ShapeEvents {

    private ShapeEvents() {
    }

    // ------------------------------------------------------------------
    // 维度加载
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ShapeManager.attach(level);
        }
    }

    // ------------------------------------------------------------------
    // 接缝/极线预加载
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        CrossingPreloader.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CrossingPreloader.clear();
    }

    // ------------------------------------------------------------------
    // 接缝包裹 / 极线推回
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (entity.isRemoved() || entity.isPassenger() || entity.getRootVehicle() != entity) {
            return;
        }
        if (entity instanceof ServerPlayer player && player.isChangingDimension()) {
            return;
        }

        WorldShape shape = ShapeManager.shapeOf(level);
        if (shape == null) {
            return;
        }

        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();

        // --- 极线环绕 ---
        double halfMeridian = shape.halfMeridian();
        double poleOffset = z - shape.equatorZ();
        if (Config.POLAR_WRAP.get() && Math.abs(poleOffset) > halfMeridian) {
            double sign = poleOffset < 0.0 ? -1.0 : 1.0;
            double poleZ = shape.equatorZ() + sign * halfMeridian;
            // 越过极线：纬度反射回地图内，经度翻转 180°（x 平移半个地图宽度）。
            double newZ = 2.0 * poleZ - z;
            double halfWidth = shape.poleHalfWidth();
            double newX = x;
            if (halfWidth > 1.0e-6) {
                double period = 2.0 * halfWidth;
                newX = x + halfWidth;
                newX -= period * Math.rint(newX / period);
            }
            teleportTree(entity, newX, newZ, shape, false, true);
            return;
        }

        // --- 兼容旧配置：极线推回（仅当极点环绕关闭时生效） ---
        double poleLimit = shape.playableHalfHeight();
        if (!Config.POLAR_WRAP.get() && Config.POLAR_PUSHBACK.get() && Math.abs(poleOffset) > poleLimit) {
            double clampedZ = shape.equatorZ() + Math.signum(poleOffset) * Math.max(0.0, poleLimit - 1.0);
            PolarPushbackEvent pushback = new PolarPushbackEvent(level, entity, shape, z, clampedZ);
            if (!NeoForge.EVENT_BUS.post(pushback).isCanceled()) {
                teleportTree(entity, x, clampedZ, shape, false, false);
            }
            return;
        }

        // --- 接缝包裹 ---
        if (!Config.WRAP_ENTITIES.get()) {
            return;
        }
        double seam = shape.seamX(z);
        if (seam <= 1.0e-6) {
            return;
        }
        double overshoot = Math.abs(x) - seam;
        if (overshoot <= shape.meridianGrace()) {
            return;
        }
        // 周期为 2 * seam 的环绕，一次映射即可处理任意深度的越界。
        double period = seam * 2.0;
        double wrappedX = x - period * Math.rint(x / period);
        SeamWrapEvent wrap = new SeamWrapEvent(level, entity, shape, x, wrappedX, z);
        if (!NeoForge.EVENT_BUS.post(wrap).isCanceled()) {
            teleportTree(entity, wrappedX, z, shape, true, false);
        }
    }

    private static void teleportTree(Entity root, double newX, double newZ, WorldShape shape,
            boolean crossedSeam, boolean crossedPole) {
        Vec3 movement = root.getKnownMovement();
        float yawDelta = crossedPole ? 180.0F : 0.0F;
        float newYaw = Mth.wrapDegrees(root.getYRot() + yawDelta);
        Vec3 newMovement = crossedPole
                ? new Vec3(-movement.x, movement.y, -movement.z)
                : movement;

        List<Entity> passengers = List.copyOf(root.getPassengers());
        double oldX = root.getX();
        double oldZ = root.getZ();

        // 先旋转朝向再传送。ServerPlayer#teleportTo 使用 RelativeMovement.ROTATION，
        // 传送包里的 yaw 是“相对当前朝向”的增量；如果先把服务端朝向改成 newYaw，
        // 增量就会变成 0，客户端仍保持旧朝向。玩家必须使用绝对旋转的传送包。
        root.setYRot(newYaw);
        root.setYHeadRot(Mth.wrapDegrees(root.getYHeadRot() + yawDelta));
        root.setYBodyRot(newYaw);
        if (root instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.teleport(newX, serverPlayer.getY(), newZ,
                    newYaw, serverPlayer.getXRot(), Set.of());
        } else {
            root.teleportTo(newX, root.getY(), newZ);
        }
        root.setDeltaMovement(newMovement);
        root.hurtMarked = true;
        root.fallDistance = 0.0F;

        for (Entity passenger : passengers) {
            if (passenger instanceof ServerPlayer player) {
                double relativeX = player.getX() - oldX;
                double relativeZ = player.getZ() - oldZ;
                if (crossedPole) {
                    // 极点环绕旋转 180°：乘客相对根载具的偏移也旋转。
                    relativeX = -relativeX;
                    relativeZ = -relativeZ;
                }
                player.connection.teleport(newX + relativeX, player.getY(), newZ + relativeZ,
                        Mth.wrapDegrees(player.getYRot() + yawDelta), player.getXRot());
                player.setDeltaMovement(newMovement);
                player.hurtMarked = true;
                player.fallDistance = 0.0F;
            }
        }

        if (crossedSeam && root instanceof ServerPlayer player && Config.ANNOUNCE_CROSSING.get()) {
            player.displayClientMessage(Component.translatable("e2generator.message.crossing",
                    format(shape.latitudeAt(newZ), true),
                    format(shape.longitudeAt(newX, newZ), false)), true);
        }
    }

    private static String format(double degrees, boolean latitude) {
        String hemisphere;
        if (latitude) {
            hemisphere = degrees >= 0.0 ? "N" : "S";
        } else {
            hemisphere = degrees >= 0.0 ? "E" : "W";
        }
        return String.format(Locale.ROOT, "%.1f°%s", Math.abs(degrees), hemisphere);
    }

    // ------------------------------------------------------------------
    // 形状同步
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        NetworkHandler.syncTo(player);
        announcePlanetInfoOnce(player);
    }

    /** 每个玩家在每个世界首次进服时显示一次星球信息；标记保存在玩家持久数据中。 */
    private static void announcePlanetInfoOnce(ServerPlayer player) {
        final String tag = "e2generator_planet_info_shown";
        if (player.getPersistentData().getBoolean(tag)) {
            return;
        }
        boolean enabled;
        try {
            enabled = Config.SHOW_PLANET_INFO_ON_JOIN.get();
        } catch (IllegalStateException ignored) {
            enabled = true;
        }
        if (!enabled) {
            return;
        }
        WorldShape shape = ShapeManager.shapeOf(player.serverLevel());
        if (shape == null) {
            return;
        }
        for (Component line : PlanetInfo.summary(player.serverLevel(), shape)) {
            player.sendSystemMessage(line);
        }
        player.getPersistentData().putBoolean(tag, true);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            NetworkHandler.syncTo(player);
            announcePlanetInfoOnce(player);
        }
    }

    // ------------------------------------------------------------------
    // 数据包形状预设（Phase 6）
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(ShapePresetManager.INSTANCE);
    }

    // ------------------------------------------------------------------
    // 命令
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        SphereCommand.register(event.getDispatcher());
    }
}
