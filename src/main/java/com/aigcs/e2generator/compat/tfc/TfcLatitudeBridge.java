package com.aigcs.e2generator.compat.tfc;

import javax.annotation.Nullable;

import com.aigcs.e2generator.AIGCsEqualEarthGenerator;
import com.aigcs.e2generator.client.ClientWorldShape;
import com.aigcs.e2generator.core.WorldShape;
import com.aigcs.e2generator.world.ShapeManager;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * TFC 纬度桥：让 TFC 的太阳位置模型与半球判断使用本模组的球面纬度。
 * <p>
 * TFC 的 {@code SolarCalculator} 默认用一个以 {@code hemisphereScale} 为周期的
 * 三角波计算纬度（北半球 / 南半球每 2 × hemisphereScale 方块翻转一次）。在有限
 * 球形世界里地图南北跨度可能远大于该周期，导致同一纬度带上反复出现"南半球"，
 * 日月高度角与季节性温度都会错乱。
 * <p>
 * 这里把 {@code z → 纬度} 的换算替换成 {@link WorldShape#latitudeAt(double)}，
 * 也就是与本模组 F3 / 地理信息 API 完全一致的纬度机制：
 * <ul>
 * <li>赤道 {@code z = equatorZ} 处为 0°，向北递增，极线处为 ±90°；</li>
 * <li>越接近极线，太阳高度角越低，季节差异越大；</li>
 * <li>南半球（纬度 &lt; 0）的季节与 TFC 默认半球逻辑相反。</li>
 * </ul>
 * <p>
 * 本类<b>不引用任何 TFC 类型</b>，TFC 未安装时不会被调用。
 */
public final class TfcLatitudeBridge {

    /** 单条目缓存：同一 tick / 同一帧内 TFC 会用相同的 z 反复查询。 */
    @Nullable
    private static volatile WorldShape cachedShape;
    private static volatile int cachedZ = Integer.MIN_VALUE;
    private static volatile float cachedRadians;

    private static boolean logged;

    private TfcLatitudeBridge() {
    }

    /**
     * 当前维度是否应当用球面纬度覆盖 TFC 的纬度计算。
     * <p>
     * 需要 TFC 已安装、{@code tfcCompatibility} 开启，并且当前维度确实挂载了
     * 球形世界形状。
     */
    public static boolean isActive() {
        return currentShape() != null;
    }

    /**
     * {@code z} 对应的球面纬度（弧度，北纬为正）；没有球形形状时返回
     * {@code null}，调用方应退回 TFC 自己的算法。
     */
    @Nullable
    public static Float latitudeRadians(int z) {
        WorldShape shape = currentShape();
        if (shape == null) {
            return null;
        }
        if (shape == cachedShape && z == cachedZ) {
            return cachedRadians;
        }
        double degrees = shape.latitudeAt(z);
        float radians = (float) Mth.clamp(Math.toRadians(degrees), -Mth.HALF_PI, Mth.HALF_PI);
        cachedShape = shape;
        cachedZ = z;
        cachedRadians = radians;
        if (!logged) {
            logged = true;
            AIGCsEqualEarthGenerator.LOGGER.info(
                    "[e2generator] TFC solar latitude now follows the spherical shape (z={} -> {}°)",
                    z, String.format(java.util.Locale.ROOT, "%.2f", degrees));
        }
        return radians;
    }

    /**
     * {@code z} 是否位于北半球；没有球形形状时返回 {@code null}。
     */
    @Nullable
    public static Boolean northernHemisphere(int z) {
        WorldShape shape = currentShape();
        return shape == null ? null : shape.latitudeAt(z) >= 0.0;
    }

    /** 缓存的形状引用，供调试 / 命令输出使用。 */
    @Nullable
    public static WorldShape shape() {
        return currentShape();
    }

    @Nullable
    private static WorldShape currentShape() {
        if (!TfcShapeBridge.isEnabled()) {
            return null;
        }
        if (FMLEnvironment.dist.isClient()) {
            // 客户端形状由服务端同步，换维度时会被清空 / 替换。
            return ClientWorldShape.get();
        }
        // 服务端：TFC 的太阳模型只用于主世界，直接查询主世界生成器上挂载的形状。
        // TFC 生成器不实现 ShapeAware 时，ShapeManager 会自动回退到 TfcShapeBridge。
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            ServerLevel overworld = server.overworld();
            if (overworld != null) {
                WorldShape shape = ShapeManager.shapeOf(overworld);
                if (shape != null) {
                    return shape;
                }
            }
        }
        return TfcShapeBridge.rawShape();
    }
}
