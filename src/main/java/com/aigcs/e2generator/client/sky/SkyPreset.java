package com.aigcs.e2generator.client.sky;

import java.util.Locale;

/**
 * 天空 / 环境视觉效果的可保存快照。
 * <p>
 * 预设只包含本模组的客户端视觉参数，不包含 HUD 位置等无关设置。
 * 构造函数会对数值做一次夹取，避免损坏的 JSON 导致渲染异常。
 * <p>
 * 日月与其它天体的缩放已移除，因此预设中也不再保存缩放倍数；旧版 JSON 中多余的
 * {@code sunScale} / {@code moonScale} / {@code celestialScale} 字段会被 Gson 忽略。
 */
public record SkyPreset(
        String name,
        boolean tiltEnabled,
        boolean tiltAuto,
        double tiltStrength,
        double manualTilt,
        boolean adAstraCompat) {

    public SkyPreset {
        if (name == null || name.isBlank()) {
            name = "Preset";
        }
        tiltStrength = clamp(tiltStrength, -2.0, 2.0, 1.0);
        manualTilt = clamp(manualTilt, -90.0, 90.0, 0.0);
    }

    /** 供界面显示的简短摘要（不参与渲染）。 */
    public String describe() {
        String tilt = this.tiltEnabled
                ? (this.tiltAuto ? String.format(Locale.ROOT, "auto x%.2f", this.tiltStrength)
                        : String.format(Locale.ROOT, "%.1f°", this.manualTilt))
                : "off";
        return String.format(Locale.ROOT, "tilt=%s", tilt);
    }

    private static double clamp(double value, double min, double max, double fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }
}
