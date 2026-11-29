package com.aigcs.e2generator.compat.tfc.mixin;

import com.aigcs.e2generator.compat.tfc.TfcLatitudeBridge;

import net.dries007.tfc.client.overworld.SolarCalculator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 TFC 的太阳 / 月亮 / 星体位置与半球判断使用本模组的球面纬度。
 * <p>
 * TFC 的 {@code SolarCalculator#getLatitude(int z, float hemisphereScale)} 是
 * 日月天顶角的唯一来源，{@code getInNorthernHemisphere} 则决定季节性温度与
 * 半球相关群系。把两者都改为读取 {@link TfcLatitudeBridge} 后：
 * <ul>
 * <li>本模组不再需要额外的 Z 轴倾斜（见 {@code SkyVisualSettings}）；</li>
 * <li>TFC 的纬度变化（昼长、太阳高度、季节）严格跟随本模组的地图纬度；</li>
 * <li>没有球形形状的维度（未启用本模组 / 非主世界）保持 TFC 原行为。</li>
 * </ul>
 * <p>
 * TFC 未安装时整个 mixin 配置由 {@code TfcMixinPlugin} 跳过。
 */
@Mixin(SolarCalculator.class)
public abstract class SolarCalculatorMixin {

    /**
     * {@code getLatitude(IF)F}：返回弧度制纬度，范围 {@code [-π/2, π/2]}。
     */
    @Inject(method = "getLatitude(IF)F", at = @At("HEAD"), cancellable = true, require = 0)
    private static void spherical$sphericalLatitude(int z, float hemisphereScale,
            CallbackInfoReturnable<Float> cir) {
        Float latitude = TfcLatitudeBridge.latitudeRadians(z);
        if (latitude != null) {
            cir.setReturnValue(latitude);
        }
    }

    /**
     * {@code getInNorthernHemisphere(IF)Z}：与本模组纬度符号保持一致。
     */
    @Inject(method = "getInNorthernHemisphere(IF)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void spherical$northernHemisphere(int z, float hemisphereScale,
            CallbackInfoReturnable<Boolean> cir) {
        Boolean northern = TfcLatitudeBridge.northernHemisphere(z);
        if (northern != null) {
            cir.setReturnValue(northern);
        }
    }
}
