package com.aigcs.e2generator.client.sky;

import com.aigcs.e2generator.ClientConfig;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

/**
 * 独立的日月轨道与食象计算。
 * <p>
 * 太阳保持原版的一天一圈，月亮使用可配置的公转周期（默认 8 个游戏日，
 * 与钻石月相周期一致）。两者不再被强制放在相对 180° 的位置，
 * 因此会出现新月（日食）与满月（月食）的对齐窗口。
 * <p>
 * 所有方法都是纯函数，只读取时间与配置，客户端渲染线程调用安全。
 */
public final class CelestialOrbits {

    private static final float TICKS_PER_DAY = 24_000.0F;
    private static final double ECLIPSE_WINDOW_DEGREES = 4.0;

    private CelestialOrbits() {
    }

    public static boolean enabled() {
        try {
            return ClientConfig.INDEPENDENT_CELESTIAL_ORBITS.get();
        } catch (IllegalStateException ignored) {
            return true;
        }
    }

    public static boolean eclipseEffects() {
        try {
            return ClientConfig.ECLIPSE_EFFECTS.get();
        } catch (IllegalStateException ignored) {
            return true;
        }
    }

    /** 太阳轨道角：与原版 {@code getTimeOfDay * 360} 完全一致。 */
    public static float sunAngle(ClientLevel level, float partialTick) {
        return level.getTimeOfDay(partialTick) * 360.0F;
    }

    /** 月亮轨道角；未启用独立轨道时返回太阳角 + 180°（原版位置）。 */
    public static float moonAngle(ClientLevel level, float partialTick) {
        float sun = sunAngle(level, partialTick);
        if (!enabled()) {
            return sun + 180.0F;
        }
        double days = (level.dayTime() + partialTick) / TICKS_PER_DAY;
        double period = moonOrbitDays();
        // t=0 时月亮在太阳对面（满月），与原版初始月相一致。
        return (float) (180.0 + (days / period) * 360.0);
    }

    /**
     * 月亮相对“原版对侧位置”的额外旋转角。
     * <p>
     * 原版月亮四边形位于太阳的正对面，因此目标角减去
     * {@code sunAngle + 180°} 就是需要在月亮绘制前追加的旋转。
     */
    public static float moonDelta(ClientLevel level, float partialTick) {
        if (!enabled()) {
            return 0.0F;
        }
        return Mth.wrapDegrees(moonAngle(level, partialTick) - sunAngle(level, partialTick) - 180.0F);
    }

    /**
     * 独立轨道下的月相索引（0 = 满月，4 = 新月），用于选择原版月相纹理。
     */
    public static int moonPhase(ClientLevel level, float partialTick) {
        if (!enabled()) {
            return level.getMoonPhase();
        }
        float difference = Mth.wrapDegrees(moonAngle(level, partialTick) - sunAngle(level, partialTick));
        return Math.floorMod(Math.round((180.0F - difference) / 45.0F), 8);
    }

    /** 日食强度：新月对齐时接近 1。 */
    public static float solarEclipseFactor(ClientLevel level, float partialTick) {
        if (!enabled() || !eclipseEffects()) {
            return 0.0F;
        }
        float separation = Math.abs(Mth.wrapDegrees(moonAngle(level, partialTick) - sunAngle(level, partialTick)));
        return eclipseFactor(separation);
    }

    /** 月食强度：满月对齐时接近 1。 */
    public static float lunarEclipseFactor(ClientLevel level, float partialTick) {
        if (!enabled() || !eclipseEffects()) {
            return 0.0F;
        }
        float separation = Math.abs(Mth.wrapDegrees(moonAngle(level, partialTick) - sunAngle(level, partialTick)));
        return eclipseFactor(180.0F - separation);
    }

    /**
     * 月亮的着色。月食时逐渐变为暗红色，其余时间保持白色。
     *
     * @return {@code [r, g, b]}，alpha 由调用方决定
     */
    public static float[] moonTint(ClientLevel level, float partialTick) {
        float factor = lunarEclipseFactor(level, partialTick);
        if (factor <= 0.0F) {
            return new float[] { 1.0F, 1.0F, 1.0F };
        }
        return new float[] {
                1.0F,
                Mth.lerp(factor, 1.0F, 0.35F),
                Mth.lerp(factor, 1.0F, 0.22F)
        };
    }

    private static float eclipseFactor(float degreesFromAlignment) {
        float t = Mth.clamp(1.0F - Math.abs(degreesFromAlignment) / (float) ECLIPSE_WINDOW_DEGREES, 0.0F, 1.0F);
        return t * t;
    }

    private static double moonOrbitDays() {
        try {
            return Math.max(1.0, ClientConfig.MOON_ORBIT_DAYS.get());
        } catch (IllegalStateException ignored) {
            return 8.0;
        }
    }
}
