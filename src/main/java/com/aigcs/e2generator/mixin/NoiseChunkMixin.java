package com.aigcs.e2generator.mixin;

import com.aigcs.e2generator.Config;
import com.aigcs.e2generator.core.WorldShape;
import com.aigcs.e2generator.world.MaskedDensity;
import com.aigcs.e2generator.world.SphericalContext;
import com.aigcs.e2generator.world.SphericalDensity;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 把 {@code NoiseRouter} 的最终密度包装成按世界形状裁剪的版本。
 * <p>
 * 只影响 {@code finalDensity} 与 {@code initialDensityWithoutJaggedness}；
 * 气候采样（温度、湿度、侵蚀等）完全不动，因此群系分布保持不变。
 * <p>
 * 投影拉伸/接缝连续性安装在 {@code NoiseChunk$NoiseInterpolator} 的填充函数上
 * （见 {@code NoiseInterpolatorMixin}），这里额外包装含水层/矿脉使用的逐点噪声字段，
 * 让它们与地形使用相同的弯曲坐标。
 */
@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin {

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/RandomState;router()Lnet/minecraft/world/level/levelgen/NoiseRouter;"), require = 0)
    private NoiseRouter spherical$wrapRouter(RandomState random) {
        NoiseRouter router = random.router();
        WorldShape shape = SphericalContext.current();
        if (shape == null || !shape.needsSamplingWarp()) {
            return router;
        }
        // 逐点采样的路由器字段：含水层、流体、矿脉。
        // 地形密度本身由插值器填充函数处理，避免在插值标记之上包装。
        return new NoiseRouter(
                SphericalDensity.wrap(router.barrierNoise(), shape),
                SphericalDensity.wrap(router.fluidLevelFloodednessNoise(), shape),
                SphericalDensity.wrap(router.fluidLevelSpreadNoise(), shape),
                SphericalDensity.wrap(router.lavaNoise(), shape),
                router.temperature(),
                router.vegetation(),
                router.continents(),
                router.erosion(),
                router.depth(),
                router.ridges(),
                router.initialDensityWithoutJaggedness(),
                router.finalDensity(),
                SphericalDensity.wrap(router.veinToggle(), shape),
                SphericalDensity.wrap(router.veinRidged(), shape),
                SphericalDensity.wrap(router.veinGap(), shape));
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;finalDensity()Lnet/minecraft/world/level/levelgen/DensityFunction;"), require = 0)
    private DensityFunction spherical$maskFinalDensity(NoiseRouter router) {
        DensityFunction delegate = router.finalDensity();
        WorldShape shape = SphericalContext.current();
        return shape == null || !spherical$densityMaskEnabled() ? delegate : new MaskedDensity(delegate, shape);
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;initialDensityWithoutJaggedness()Lnet/minecraft/world/level/levelgen/DensityFunction;"), require = 0)
    private DensityFunction spherical$maskInitialDensity(NoiseRouter router) {
        DensityFunction delegate = router.initialDensityWithoutJaggedness();
        WorldShape shape = SphericalContext.current();
        return shape == null || !spherical$densityMaskEnabled() ? delegate : new MaskedDensity(delegate, shape);
    }

    /** c2me 等模组的退化开关：关闭后仍保留平坦海洋、群系/结构/特征过滤与实体包裹。 */
    private static boolean spherical$densityMaskEnabled() {
        try {
            return Config.DENSITY_MASK.get();
        } catch (IllegalStateException ignored) {
            return true;
        }
    }
}
