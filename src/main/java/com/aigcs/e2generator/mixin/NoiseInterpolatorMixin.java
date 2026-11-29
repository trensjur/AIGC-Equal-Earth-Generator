package com.aigcs.e2generator.mixin;

import com.aigcs.e2generator.core.WorldShape;
import com.aigcs.e2generator.world.SphericalContext;
import com.aigcs.e2generator.world.SphericalDensity;

import net.minecraft.world.level.levelgen.DensityFunction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 在插值器（{@code NoiseChunk$NoiseInterpolator}）的填充函数上安装
 * {@link SphericalDensity}。
 * <p>
 * 这是安全的位置：包装器位于原版 3D 插值标记<b>内部</b>，因此：
 * <ul>
 * <li>插值缓存/快速填充仍然有效；</li>
 * <li>插值网格的每个角点都使用投影拉伸后的噪声坐标；</li>
 * <li>不会在根密度函数上包装而导致原版插值器退化为逐方块计算。</li>
 * </ul>
 * 形状来自 {@link SphericalContext#current()}：{@code NoiseChunk} 的构造
 * 发生在 {@code createNoiseChunk}/{@code iterateNoiseColumn} 的上下文内。
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.NoiseChunk$NoiseInterpolator")
public abstract class NoiseInterpolatorMixin {

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, index = 2, require = 0)
    private static DensityFunction spherical$wrapFiller(DensityFunction noiseFiller) {
        WorldShape shape = SphericalContext.current();
        return SphericalDensity.wrap(noiseFiller, shape);
    }
}
