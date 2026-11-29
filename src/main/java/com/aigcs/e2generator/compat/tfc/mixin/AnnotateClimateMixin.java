package com.aigcs.e2generator.compat.tfc.mixin;

import com.aigcs.e2generator.compat.tfc.TfcClimateAdapter;
import com.aigcs.e2generator.compat.tfc.TfcShapeBridge;
import com.aigcs.e2generator.core.WorldShape;

import net.dries007.tfc.world.region.Region;
import net.dries007.tfc.world.region.RegionGenerator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 TFC 完成 region 气候标注后，按星球纬度调整基准温度。
 * <p>
 * 该注入点位于 {@code ChooseBiomes} 之前，因此不仅影响 F3 / 气候面板，
 * 也会实际改变 TFC 群系选择（高纬度更容易出现寒冷、冰川群系）。
 * <p>
 * TFC 未安装时整个 mixin 配置由 {@code TfcMixinPlugin} 跳过。
 */
@Mixin(targets = "net.dries007.tfc.world.region.AnnotateClimate")
public abstract class AnnotateClimateMixin {

    @Inject(method = "apply", at = @At("TAIL"), require = 0)
    private void spherical$applyLatitudeClimate(RegionGenerator.Context context, CallbackInfo ci) {
        WorldShape shape = TfcShapeBridge.rawShape();
        if (!TfcClimateAdapter.isActive(shape)) {
            return;
        }
        for (Region.Point point : context.region.points()) {
            point.temperature = TfcClimateAdapter.adjust(shape, point.x, point.z, point.temperature);
        }
    }
}
