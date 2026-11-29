package com.aigcs.e2generator.compat.tfc;

import java.util.Locale;

import javax.annotation.Nullable;

import com.aigcs.e2generator.core.WorldShape;

import net.dries007.tfc.client.overworld.SolarCalculator;

/**
 * TFC 太阳纬度探针：供 {@code /sphere compat} 输出运行时校验结果。
 * <p>
 * 直接调用 TFC 的 {@code SolarCalculator#getLatitude(int, float)}，与
 * {@link WorldShape#latitudeAt(double)} 的期望值比较。如果
 * {@code SolarCalculatorMixin} 没有生效（TFC 改版 / 注入点改名），这里会显示
 * {@code MISMATCH}，便于在不进游戏的情况下快速定位兼容性问题。
 * <p>
 * 本类引用 TFC 类型，只在 TFC 已加载时由命令反射式调用；TFC 未安装时不会被
 * 加载。
 */
public final class TfcSolarProbe {

    private TfcSolarProbe() {
    }

    /**
     * @return 一行人类可读的校验结果；没有球形形状时返回 {@code null}
     */
    @Nullable
    public static String describe() {
        WorldShape shape = TfcLatitudeBridge.shape();
        if (shape == null) {
            return null;
        }
        int z = (int) Math.round(shape.zAtLatitude(45.0));
        // 与 TFC 的默认 hemisphereScale 无关：mixin 生效时该参数会被忽略。
        float actualRadians = SolarCalculator.getLatitude(z, 10_000.0F);
        boolean northern = SolarCalculator.getInNorthernHemisphere(z, 10_000.0F);
        double expectedDegrees = shape.latitudeAt(z);
        double actualDegrees = Math.toDegrees(actualRadians);
        boolean latitudeOk = Math.abs(expectedDegrees - actualDegrees) < 0.01;
        boolean hemisphereOk = northern == (expectedDegrees >= 0.0);
        return String.format(Locale.ROOT,
                "z=%d expected=%.2f° actual=%.2f° (%s); hemisphere=%s (%s)",
                z, expectedDegrees, actualDegrees, latitudeOk ? "OK" : "MISMATCH",
                northern ? "north" : "south", hemisphereOk ? "OK" : "MISMATCH");
    }
}
