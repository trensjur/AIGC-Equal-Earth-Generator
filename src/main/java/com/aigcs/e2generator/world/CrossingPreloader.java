package com.aigcs.e2generator.world;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import com.aigcs.e2generator.Config;
import com.aigcs.e2generator.core.WorldShape;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * 接缝/极点穿越预加载。
 * <p>
 * 玩家在边界附近时，提前在<b>包裹后的目标位置</b>周围添加区块票据，使目标区块
 * 在真正传送前完成加载与地形生成。票据使用较短寿命并定期刷新，离开边界后自动
 * 过期，不会永久强制加载区块。
 * <p>
 * 只在服务端主线程运行，不涉及区块存储/生成器的内部结构，对 c2me 等并行生成
 * 模组保持安全。
 */
public final class CrossingPreloader {

    /** 自定义票据：寿命 600 tick；玩家靠近边界期间每 200 tick 刷新一次。 */
    private static final TicketType<ChunkPos> PRELOAD = TicketType.create(
            "e2generator_preload", Comparator.comparingLong(ChunkPos::toLong), 600);
    private static final int REFRESH_INTERVAL = 200;
    private static final int TTL = 400;

    private static final Map<ResourceKey<Level>, Map<Long, ActiveTicket>> TICKETS = new HashMap<>();

    private CrossingPreloader() {
    }

    public static void tick(MinecraftServer server) {
        if (!Config.PRELOAD_ENABLED.get()) {
            clear();
            return;
        }

        long now = server.getTickCount();
        int radius = Config.PRELOAD_RADIUS_CHUNKS.get();
        double distance = Config.PRELOAD_DISTANCE.get();

        for (ServerLevel level : server.getAllLevels()) {
            WorldShape shape = ShapeManager.shapeOf(level);
            if (shape == null) {
                continue;
            }

            Set<ChunkPos> needed = new HashSet<>();
            for (ServerPlayer player : level.players()) {
                collectDestinations(shape, player, distance, needed);
            }

            Map<Long, ActiveTicket> tickets = TICKETS.computeIfAbsent(level.dimension(),
                    key -> new HashMap<>());

            for (ChunkPos pos : needed) {
                long key = pos.toLong();
                ActiveTicket ticket = tickets.get(key);
                if (ticket == null) {
                    ticket = new ActiveTicket(pos, radius, now);
                    tickets.put(key, ticket);
                    level.getChunkSource().addRegionTicket(PRELOAD, pos, radius, pos);
                } else if (now - ticket.lastRefresh >= REFRESH_INTERVAL) {
                    // 同一票据再次添加会更新 createdTick，从而延长寿命。
                    level.getChunkSource().addRegionTicket(PRELOAD, pos, ticket.radius, pos);
                    ticket.lastRefresh = now;
                }
                ticket.lastNeeded = now;
            }

            Iterator<Map.Entry<Long, ActiveTicket>> iterator = tickets.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Long, ActiveTicket> entry = iterator.next();
                ActiveTicket ticket = entry.getValue();
                if (now - ticket.lastNeeded > TTL) {
                    level.getChunkSource().removeRegionTicket(PRELOAD, ticket.pos, ticket.radius, ticket.pos);
                    iterator.remove();
                }
            }
        }

        // 维度卸载/服务器切换后清理残留状态。
        TICKETS.keySet().removeIf(dimension -> server.getLevel(dimension) == null);
    }

    public static void clear() {
        TICKETS.clear();
    }

    private static void collectDestinations(WorldShape shape, ServerPlayer player, double distance,
            Set<ChunkPos> output) {
        double x = player.getX();
        double z = player.getZ();
        double equator = shape.equatorZ();
        double halfMeridian = shape.halfMeridian();

        // 接缝：地图内预加载对侧接缝附近；已经越界时用与实际包裹一致
        // 的周期公式（避免在 grace 区间内偏移 2 * overshoot）。
        double seam = shape.seamX(z);
        if (Config.WRAP_ENTITIES.get() && seam - Math.abs(x) < distance) {
            double destinationX;
            if (Math.abs(x) <= seam) {
                // 玩家还需要先走到接缝；真正落点在对侧接缝附近。
                destinationX = Math.copySign(seam, -x);
            } else {
                double period = 2.0 * seam;
                destinationX = x - period * Math.rint(x / period);
            }
            output.add(chunkAt(destinationX, z));
        }

        // 极点：包裹后的位置是经度翻转 180°、纬度关于极线反射。
        double poleDistance = halfMeridian - Math.abs(z - equator);
        if (Config.POLAR_WRAP.get() && poleDistance < distance) {
            double sign = z < equator ? -1.0 : 1.0;
            double poleZ = equator + sign * halfMeridian;
            double destinationZ;
            if (Math.abs(z - equator) > halfMeridian) {
                // 已经越界：与实际包裹公式一致。
                destinationZ = 2.0 * poleZ - z;
            } else {
                // 从地图内接近：实际包裹发生在极线处，预加载极点附近。
                destinationZ = poleZ;
            }

            double destinationX = x;
            double halfWidth = shape.poleHalfWidth();
            if (halfWidth > 1.0e-6) {
                double period = 2.0 * halfWidth;
                destinationX = x + halfWidth;
                destinationX -= period * Math.rint(destinationX / period);
            }
            output.add(chunkAt(destinationX, destinationZ));
        }
    }

    private static ChunkPos chunkAt(double x, double z) {
        return new ChunkPos(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
    }

    private static final class ActiveTicket {
        private final ChunkPos pos;
        private final int radius;
        private long lastRefresh;
        private long lastNeeded;

        private ActiveTicket(ChunkPos pos, int radius, long now) {
            this.pos = pos;
            this.radius = radius;
            this.lastRefresh = now;
            this.lastNeeded = now;
        }
    }
}
