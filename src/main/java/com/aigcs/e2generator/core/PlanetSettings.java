package com.aigcs.e2generator.core;

/**
 * 世界生成控制器中选择的"星球参数"。
 * <p>
 * 这些参数只在<b>新建世界</b>时生效；创建完成后世界形状写入存档，不再改变。
 *
 * @param radiusChunks         星球半径（区块）
 * @param allowPolarContinents 允许大陆跨极线连续生成
 * @param allowCrossBoundary   允许大陆跨接缝连续生成
 * @param latitudeClimate      按纬度气候偏置群系温度
 * @param projectionScale      按 Equal Earth 投影比例拉伸地形/群系噪声
 */
public record PlanetSettings(double radiusChunks, boolean allowPolarContinents, boolean allowCrossBoundary,
        boolean latitudeClimate, boolean projectionScale) {

    /** 兼容旧调用：不启用纬度气候与投影拉伸。 */
    public PlanetSettings(double radiusChunks, boolean allowPolarContinents, boolean allowCrossBoundary) {
        this(radiusChunks, allowPolarContinents, allowCrossBoundary, false, false);
    }
}
