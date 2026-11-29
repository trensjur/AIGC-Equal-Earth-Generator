package com.aigcs.e2generator.world;

import com.aigcs.e2generator.core.WorldShape;

import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * 群系气候采样适配：
 * <ul>
 * <li>与地形共用 {@link SphericalDensity} 的投影拉伸 / 接缝 / 极线连续性；</li>
 * <li>可选地按纬度降低温度，让寒冷群系更倾向出现在高纬度。</li>
 * </ul>
 * 只在需要时替换 {@link Climate.Sampler#sample(int, int, int)} 的结果，
 * 不修改原版气候参数表。
 */
public final class SphericalClimate {

    private SphericalClimate() {
    }

    public static Climate.TargetPoint sample(Climate.Sampler sampler, WorldShape shape,
            int quartX, int quartY, int quartZ) {
        if (!shape.needsSamplingWarp() && !shape.latitudeClimate()) {
            return sampler.sample(quartX, quartY, quartZ);
        }

        int x = QuartPos.toBlock(quartX);
        int y = QuartPos.toBlock(quartY);
        int z = QuartPos.toBlock(quartZ);

        double temperature = sampleFunction(sampler.temperature(), shape, x, y, z);
        double humidity = sampleFunction(sampler.humidity(), shape, x, y, z);
        double continentalness = sampleFunction(sampler.continentalness(), shape, x, y, z);
        double erosion = sampleFunction(sampler.erosion(), shape, x, y, z);
        double depth = sampleFunction(sampler.depth(), shape, x, y, z);
        double weirdness = sampleFunction(sampler.weirdness(), shape, x, y, z);

        float adjustedTemperature = (float) shape.adjustTemperature(temperature, z);
        return Climate.target(
                adjustedTemperature,
                (float) humidity,
                (float) continentalness,
                (float) erosion,
                (float) depth,
                (float) weirdness);
    }

    private static double sampleFunction(DensityFunction function, WorldShape shape, int x, int y, int z) {
        if (shape.needsSamplingWarp()) {
            return SphericalDensity.sample(function, shape, x, y, z);
        }
        return function.compute(new DensityFunction.SinglePointContext(x, y, z));
    }
}
