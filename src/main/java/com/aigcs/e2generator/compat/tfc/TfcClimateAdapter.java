package com.aigcs.e2generator.compat.tfc;

import javax.annotation.Nullable;

import com.aigcs.e2generator.Config;
import com.aigcs.e2generator.core.WorldShape;

import net.minecraft.util.Mth;

/**
 * TFC 群系气候的纬度适配。
 * <p>
 * TFC 的 {@code AnnotateClimate} 用噪声生成 region 的基准温度，
 * 纬度只影响季节变化，不会让高纬度自然变冷。这里在 region 气候标注完成后，
 * 按星球纬度给 {@code point.temperature} 叠加一个负偏移；随后 TFC 的
 * {@code ChooseBiomes}、{@code ChunkData} 与气候查询都会自然使用这个温度。
 * <p>
 * 计算只依赖不可变形状与线程本地的 region 数据，不共享可变状态；
 * TFC 的并发生成线程可以安全调用。
 */
public final class TfcClimateAdapter {

    private TfcClimateAdapter() {
    }

    /** 是否应当对 TFC 的群系气候应用纬度偏移。 */
    public static boolean isActive(@Nullable WorldShape shape) {
        if (shape == null) {
            return false;
        }
        if (!booleanConfig(Config.TFC_CLIMATE_ADAPTATION, true)) {
            return false;
        }
        // 显式开启纬度气候，或允许 TFC 自动开启时生效。
        return shape.latitudeClimate() || booleanConfig(Config.TFC_AUTO_LATITUDE_CLIMATE, true);
    }

    /**
     * 调整 TFC region 网格点的基准温度（摄氏度）。
     *
     * @param shape 当前不可变世界形状
     * @param gridX TFC region 网格 x
     * @param gridZ TFC region 网格 z
     * @param base  TFC 原本的 point.temperature
     * @return 叠加纬度降温后的温度
     */
    public static float adjust(WorldShape shape, int gridX, int gridZ, float base) {
        if (!Float.isFinite(base)) {
            return base;
        }
        double blockZ = TfcShapeBridge.gridToBlock(gridZ);
        double latitude = Math.abs(shape.latitudeAt(blockZ));
        double t = Mth.clamp(latitude / 90.0, 0.0, 1.0);
        double strength = shape.latitudeClimateStrength();
        if (strength <= 0.0) {
            return base;
        }
        double range = doubleConfig(Config.TFC_POLAR_TEMPERATURE_DROP, 30.0);
        double drop = strength * range * Math.pow(t, 1.5);
        return (float) Mth.clamp(base - drop, -40.0, 60.0);
    }

    private static boolean booleanConfig(net.neoforged.neoforge.common.ModConfigSpec.BooleanValue value,
            boolean fallback) {
        try {
            return value.get();
        } catch (IllegalStateException ignored) {
            return fallback;
        }
    }

    private static double doubleConfig(net.neoforged.neoforge.common.ModConfigSpec.DoubleValue value,
            double fallback) {
        try {
            return value.get();
        } catch (IllegalStateException ignored) {
            return fallback;
        }
    }
}
