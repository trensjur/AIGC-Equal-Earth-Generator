package com.aigcs.e2generator.client.sky;

import java.util.OptionalDouble;

import javax.annotation.Nullable;

import com.aigcs.e2generator.ClientConfig;
import com.aigcs.e2generator.api.SphericalWorldApi;
import com.aigcs.e2generator.compat.ModCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * 天空 / 环境视觉参数读取与应用。
 * <p>
 * 所有数值都在这里集中处理，Mixin 只负责在渲染时调用。
 * <p>
 * 本模组不再缩放任何太阳、月亮或其它天体：缩放一律使用原版 / 联动模组的
 * 原始渲染值。与纬度相关的视觉差异只有两种情况：
 * <ul>
 * <li>安装了群峦传说次世代（TFC）时，由 TFC 的太阳位置模型按本模组的球面纬度
 * 计算日月的天顶角与方位角，此时本模组不再额外施加 Z 轴轨道倾斜；</li>
 * <li>没有 TFC 时，按玩家纬度给日月轨道追加一个 Z 轴倾斜。</li>
 * </ul>
 */
public final class SkyVisualSettings {

    /**
     * 非球形维度没有赤道信息，用 z 坐标估算一个纬度：
     * {@code z = 30000} 对应 ±90°。球形维度优先使用真实纬度。
     */
    private static final double FALLBACK_LATITUDE_BLOCKS = 30000.0;

    private SkyVisualSettings() {
    }

    /** 是否由 TFC 的纬度太阳模型接管日月 / 星体位置。 */
    public static boolean tfcSkyLatitudeEnabled() {
        if (!ModCompat.isTfcLoaded()) {
            return false;
        }
        try {
            return ClientConfig.TFC_LATITUDE_SKY.get();
        } catch (IllegalStateException ignored) {
            return true;
        }
    }

    /**
     * 当前应施加的日月轨道倾斜角（度）。
     * <p>
     * 安装了 TFC 且启用了 {@code tfcLatitudeSky} 时返回 0：TFC 的
     * {@code SolarCalculator} 已经用纬度决定日月的天顶角，再叠加本模组的倾斜会
     * 造成重复偏移。
     * <p>
     * 自动模式下取玩家当前纬度乘以强度；非球形维度退化为
     * {@code z / 30000 * 90°}。手动模式直接返回配置的固定角度。
     */
    public static double tiltDegrees() {
        if (tfcSkyLatitudeEnabled()) {
            return 0.0;
        }
        if (!ClientConfig.SKY_TILT_ENABLED.get()) {
            return 0.0;
        }
        if (!ClientConfig.SKY_TILT_AUTO.get()) {
            return Mth.clamp(ClientConfig.SKY_MANUAL_TILT.get(), -90.0, 90.0);
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Player player = minecraft.player;
        if (level == null || player == null) {
            return 0.0;
        }

        OptionalDouble sphericalLatitude = SphericalWorldApi.getLatitude(level, player.getZ());
        double latitude = sphericalLatitude.isPresent()
                ? sphericalLatitude.getAsDouble()
                : Mth.clamp(player.getZ() / FALLBACK_LATITUDE_BLOCKS * 90.0, -90.0, 90.0);
        return Mth.clamp(latitude * ClientConfig.SKY_TILT_STRENGTH.get(), -89.0, 89.0);
    }

    /** 当前配置的快照，用于保存到预设槽位。 */
    public static SkyPreset capture(String name) {
        return new SkyPreset(
                name,
                ClientConfig.SKY_TILT_ENABLED.get(),
                ClientConfig.SKY_TILT_AUTO.get(),
                ClientConfig.SKY_TILT_STRENGTH.get(),
                ClientConfig.SKY_MANUAL_TILT.get(),
                ClientConfig.AD_ASTRA_COMPAT.get());
    }

    /** 应用预设并立即写回客户端配置文件。 */
    public static void apply(@Nullable SkyPreset preset) {
        if (preset == null) {
            return;
        }
        ClientConfig.SKY_TILT_ENABLED.set(preset.tiltEnabled());
        ClientConfig.SKY_TILT_AUTO.set(preset.tiltAuto());
        ClientConfig.SKY_TILT_STRENGTH.set(preset.tiltStrength());
        ClientConfig.SKY_MANUAL_TILT.set(preset.manualTilt());
        ClientConfig.AD_ASTRA_COMPAT.set(preset.adAstraCompat());
        ClientConfig.save();
    }

    /** 把天空 / 环境设置恢复为默认值（不重置 HUD 设置）。 */
    public static void resetToDefaults() {
        ClientConfig.SKY_TILT_ENABLED.set(ClientConfig.SKY_TILT_ENABLED.getDefault());
        ClientConfig.SKY_TILT_AUTO.set(ClientConfig.SKY_TILT_AUTO.getDefault());
        ClientConfig.SKY_TILT_STRENGTH.set(ClientConfig.SKY_TILT_STRENGTH.getDefault());
        ClientConfig.SKY_MANUAL_TILT.set(ClientConfig.SKY_MANUAL_TILT.getDefault());
        ClientConfig.AD_ASTRA_COMPAT.set(ClientConfig.AD_ASTRA_COMPAT.getDefault());
        ClientConfig.save();
    }
}
