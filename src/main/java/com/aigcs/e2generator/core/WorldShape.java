package com.aigcs.e2generator.core;

import javax.annotation.Nullable;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/**
 * 世界的"球形"形状描述：一张有限的地图 + 可环绕的接缝 + 投影形状的大陆掩码。
 * <p>
 * 该对象<b>不可变</b>：创建后只读，所有查找表在构造时生成。可以安全地跨线程使用
 * （c2me 等并行区块生成模组）。
 * <p>
 * 坐标约定（与 Minecraft 一致）：z 向北为负，赤道位于 {@code equatorZ}。
 */
public final class WorldShape {

    public static final int FORMAT_VERSION = 2;

    /** 接缝/极线连续性混合的默认宽度（方块）。 */
    public static final double DEFAULT_BLEND_WIDTH = 192.0;
    /**
     * 镜像带宽度下限：接缝/极线外多少方块内仍然生成镜像地形。
     * 该值需要覆盖客户端最大视距，否则玩家站在边界内会看到地图外突然变成海洋。
     */
    private static final double MIN_MIRROR_BAND = 1024.0;

    private final BoundaryMode boundaryMode;
    private final EqualEarthProjection projection;
    /** 接缝海洋缓冲带宽度（方块）。 */
    private final double seamBuffer;
    /** 极线海洋缓冲带宽度（方块）。 */
    private final double polarBuffer;
    /** 陆地边缘的软过渡宽度（方块）。 */
    private final double softEdgeWidth;
    /** 结构/特征距离边界的最小余量（方块）。 */
    private final double structureMargin;
    /** 越过接缝多少格后触发包裹（避免在边缘反复触发）。 */
    private final double meridianGrace;
    /** 地图外海洋的海床高度。 */
    private final int oceanFloorY;
    /** 地图外的兜底海洋群系。 */
    private final ResourceLocation fallbackBiome;
    /** 是否允许大陆跨接缝连续生成（关闭接缝海洋缓冲并启用接缝混合）。 */
    private final boolean seamContinents;
    /** 是否允许大陆跨极线连续生成（关闭极线海洋缓冲并启用极线混合）。 */
    private final boolean polarContinents;
    /** 是否按纬度气候偏置群系温度。 */
    private final boolean latitudeClimate;
    /** 纬度气候偏置强度（0 = 关闭，1 = 默认）。 */
    private final double latitudeClimateStrength;
    /** 是否按 Equal Earth 投影的经纬向比例拉伸噪声采样坐标。 */
    private final boolean projectionScale;
    /** 投影拉伸强度（0 = 关闭，1 = 默认）。 */
    private final double projectionScaleStrength;
    /** 接缝/极线连续性混合宽度（方块）。 */
    private final double blendWidth;

    /**
     * 兼容旧调用方的构造函数：不启用接缝/极线连续大陆、纬度气候与投影拉伸。
     */
    public WorldShape(BoundaryMode boundaryMode, EqualEarthProjection projection,
            double seamBuffer, double polarBuffer, double softEdgeWidth,
            double structureMargin, double meridianGrace,
            int oceanFloorY, ResourceLocation fallbackBiome) {
        this(boundaryMode, projection, seamBuffer, polarBuffer, softEdgeWidth, structureMargin,
                meridianGrace, oceanFloorY, fallbackBiome, false, false, false, 1.0, false, 1.0,
                DEFAULT_BLEND_WIDTH);
    }

    public WorldShape(BoundaryMode boundaryMode, EqualEarthProjection projection,
            double seamBuffer, double polarBuffer, double softEdgeWidth,
            double structureMargin, double meridianGrace,
            int oceanFloorY, ResourceLocation fallbackBiome,
            boolean seamContinents, boolean polarContinents,
            boolean latitudeClimate, double latitudeClimateStrength,
            boolean projectionScale, double projectionScaleStrength,
            double blendWidth) {
        this.boundaryMode = boundaryMode == null ? BoundaryMode.OUTLINE : boundaryMode;
        this.projection = projection;
        this.seamBuffer = Math.max(0.0, seamBuffer);
        this.polarBuffer = Math.max(0.0, polarBuffer);
        this.softEdgeWidth = Math.max(1.0, softEdgeWidth);
        this.structureMargin = Math.max(0.0, structureMargin);
        this.meridianGrace = Math.max(0.0, meridianGrace);
        this.oceanFloorY = oceanFloorY;
        this.fallbackBiome = fallbackBiome == null ? Biomes.DEEP_OCEAN.location() : fallbackBiome;
        this.seamContinents = seamContinents;
        this.polarContinents = polarContinents;
        this.latitudeClimate = latitudeClimate;
        this.latitudeClimateStrength = clamp(latitudeClimateStrength, 0.0, 3.0);
        this.projectionScale = projectionScale;
        this.projectionScaleStrength = clamp(projectionScaleStrength, 0.0, 2.0);
        this.blendWidth = clamp(blendWidth, 0.0, 2048.0);
    }

    // ------------------------------------------------------------------
    // 基本属性
    // ------------------------------------------------------------------

    public BoundaryMode boundaryMode() {
        return this.boundaryMode;
    }

    public EqualEarthProjection projection() {
        return this.projection;
    }

    public double halfMeridian() {
        return this.projection.halfMeridian();
    }

    public double equatorZ() {
        return this.projection.equatorZ();
    }

    public double seamBuffer() {
        return this.seamBuffer;
    }

    public double polarBuffer() {
        return this.polarBuffer;
    }

    public double softEdgeWidth() {
        return this.softEdgeWidth;
    }

    public double structureMargin() {
        return this.structureMargin;
    }

    public double meridianGrace() {
        return this.meridianGrace;
    }

    public int oceanFloorY() {
        return this.oceanFloorY;
    }

    public ResourceLocation fallbackBiome() {
        return this.fallbackBiome;
    }

    public ResourceKey<Biome> fallbackBiomeKey() {
        return ResourceKey.create(Registries.BIOME, this.fallbackBiome);
    }

    /** 是否允许大陆跨接缝连续生成。 */
    public boolean seamContinents() {
        return this.seamContinents;
    }

    /** 是否允许大陆跨极线连续生成。 */
    public boolean polarContinents() {
        return this.polarContinents;
    }

    /** 是否按纬度气候偏置群系温度。 */
    public boolean latitudeClimate() {
        return this.latitudeClimate;
    }

    public double latitudeClimateStrength() {
        return this.latitudeClimateStrength;
    }

    /** 是否按 Equal Earth 投影的经纬向比例拉伸噪声采样坐标。 */
    public boolean projectionScale() {
        return this.projectionScale;
    }

    public double projectionScaleStrength() {
        return this.projectionScaleStrength;
    }

    /** 接缝/极线连续性混合宽度（方块）。 */
    public double blendWidth() {
        return this.blendWidth;
    }

    /** 可玩区域的半高（已扣除极线缓冲）。 */
    public double playableHalfHeight() {
        return Math.max(0.0, this.projection.halfMeridian() - this.polarBuffer);
    }

    /** 北/南极线处的半宽（用于跨极点时把经度平移 180°）。 */
    public double poleHalfWidth() {
        return seamX(this.projection.equatorZ() - this.projection.halfMeridian());
    }

    /** 噪声采样是否需要做投影拉伸或接缝/极线连续性处理。 */
    public boolean needsSamplingWarp() {
        return this.projectionScale || this.seamContinents || this.polarContinents;
    }

    /** 镜像带宽度（接缝/极线外仍然生成镜像地形的范围）。 */
    public double mirrorBand() {
        return Math.max(MIN_MIRROR_BAND, this.blendWidth * 6.0);
    }

    // ------------------------------------------------------------------
    // 接缝 / 极线连续性
    // ------------------------------------------------------------------

    /** 把 z 反射回地图内（仅用于缩放计算，不影响世界坐标）。 */
    public double reflectPoleZ(double z) {
        double equator = this.projection.equatorZ();
        double half = this.projection.halfMeridian();
        double offset = z - equator;
        if (offset > half) {
            offset = half - Math.min(offset - half, 2.0 * half);
        } else if (offset < -half) {
            offset = -half + Math.min(-offset - half, 2.0 * half);
        }
        return equator + offset;
    }

    /**
     * 把接缝外的 x 镜像回地图内。只在镜像带内生效；更远处保持原样，由掩码裁成海洋。
     */
    public double canonicalX(double x, double z) {
        double canonicalZ = canonicalZ(z);
        double shifted = x;
        // 越过极线后经度翻转 180°：x -> x + 半个地图宽度，并按地图宽度取模。
        if (this.polarContinents
                && Math.abs(z - this.projection.equatorZ()) > this.projection.halfMeridian()) {
            double halfWidth = poleHalfWidth();
            if (halfWidth > 1.0e-6) {
                double period = 2.0 * halfWidth;
                shifted = x + halfWidth;
                shifted -= period * Math.rint(shifted / period);
            }
        }
        if (!this.seamContinents) {
            return shifted;
        }
        double seam = seamX(canonicalZ);
        if (seam <= 1.0e-6) {
            return shifted;
        }
        double distance = Math.abs(shifted) - seam;
        if (distance <= 0.0 || distance > Math.min(seam, mirrorBand())) {
            return shifted;
        }
        return Math.copySign(2.0 * seam - Math.abs(shifted), shifted);
    }

    /**
     * 把极线外的 z 反射回地图内。只在镜像带内生效。
     */
    public double canonicalZ(double z) {
        if (!this.polarContinents) {
            return z;
        }
        double equator = this.projection.equatorZ();
        double half = this.projection.halfMeridian();
        double offset = z - equator;
        double distance = Math.abs(offset) - half;
        if (distance <= 0.0 || distance > mirrorBand()) {
            return z;
        }
        double reflected = 2.0 * half - Math.abs(offset);
        return equator + Math.signum(offset) * Math.max(-half, reflected);
    }

    /** 接缝混合权重：接缝处为 0.5，向内平滑衰减到 0。 */
    public double seamBlendWeight(double x, double z) {
        if (!this.seamContinents || this.blendWidth <= 0.0) {
            return 0.0;
        }
        double seam = seamX(z);
        double width = Math.min(this.blendWidth, seam);
        if (width <= 0.0) {
            return 0.0;
        }
        double distance = Math.max(0.0, seam - Math.abs(x));
        return blendProfile(distance, width);
    }

    /** 混合权重：边界处 0.5，至少覆盖一个包裹余量的平台，再平滑衰减到 0。 */
    private double blendProfile(double distance, double width) {
        if (distance >= width) {
            return 0.0;
        }
        double plateau = Math.min(width * 0.5, Math.max(8.0, this.meridianGrace * 2.0));
        if (distance <= plateau) {
            return 0.5;
        }
        double span = width - plateau;
        if (span <= 1.0e-9) {
            return 0.5;
        }
        double t = 1.0 - (distance - plateau) / span;
        return 0.5 * t * t * (3.0 - 2.0 * t);
    }

    /** 极线混合权重：极线处为 0.5，向内平滑衰减到 0。 */
    public double poleBlendWeight(double z) {
        if (!this.polarContinents || this.blendWidth <= 0.0) {
            return 0.0;
        }
        double equator = this.projection.equatorZ();
        double half = this.projection.halfMeridian();
        double width = Math.min(this.blendWidth, half);
        if (width <= 0.0) {
            return 0.0;
        }
        double distance = Math.max(0.0, half - Math.abs(z - equator));
        return blendProfile(distance, width);
    }

    /** 跨极点的经度镜像：x -> x + 半个地图宽度（按极点处的宽度取模）。 */
    public double poleMirrorX(double x) {
        double halfWidth = poleHalfWidth();
        if (halfWidth <= 1.0e-6) {
            return x;
        }
        double period = 2.0 * halfWidth;
        double value = x + halfWidth;
        value -= period * Math.rint(value / period);
        return value;
    }

    /** 经向（x）缩放：高纬度处地图横向被拉伸，需要压缩噪声 x 采样。 */
    public double samplingScaleX(double z) {
        if (!this.projectionScale || this.projectionScaleStrength <= 0.0) {
            return 1.0;
        }
        double scale = this.projection.normalizedEastScaleAtZ(reflectPoleZ(z));
        scale = clamp(scale, 1.0 / EqualEarthProjection.SCALE_LIMIT, EqualEarthProjection.SCALE_LIMIT);
        double adjusted = 1.0 + this.projectionScaleStrength * (scale - 1.0);
        return clamp(adjusted, 1.0 / EqualEarthProjection.SCALE_LIMIT, EqualEarthProjection.SCALE_LIMIT);
    }

    /** 纬向（z）缩放：极线附近地图纵向被压缩，需要拉伸噪声 z 采样。 */
    public double samplingScaleZ(double z) {
        if (!this.projectionScale || this.projectionScaleStrength <= 0.0) {
            return 1.0;
        }
        double scale = this.projection.normalizedNorthScaleAtZ(reflectPoleZ(z));
        scale = clamp(scale, 1.0 / EqualEarthProjection.SCALE_LIMIT, EqualEarthProjection.SCALE_LIMIT);
        double adjusted = 1.0 + this.projectionScaleStrength * (scale - 1.0);
        return clamp(adjusted, 1.0 / EqualEarthProjection.SCALE_LIMIT, EqualEarthProjection.SCALE_LIMIT);
    }

    /** 按纬度调节群系温度：高纬度更冷。 */
    public double adjustTemperature(double baseTemperature, double z) {
        if (!this.latitudeClimate || this.latitudeClimateStrength <= 0.0) {
            return baseTemperature;
        }
        double latitude = Math.abs(latitudeAt(canonicalZ(z))) / 90.0;
        double t = clamp(latitude, 0.0, 1.0);
        double shift = this.latitudeClimateStrength * 1.05 * Math.pow(t, 1.5);
        return clamp(baseTemperature - shift, -1.0, 1.0);
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : (value > max ? max : value);
    }

    // ------------------------------------------------------------------
    // 几何
    // ------------------------------------------------------------------

    /**
     * 给定 z 处接缝的 x 坐标。
     * <ul>
     * <li>矩形模式：恒为赤道半宽；</li>
     * <li>投影轮廓模式：随纬度收缩的 Equal Earth 半宽。</li>
     * </ul>
     */
    public double seamX(double z) {
        return this.boundaryMode == BoundaryMode.RECTANGLE
                ? this.projection.equatorHalfWidth()
                : this.projection.halfWidthAtZ(z);
    }

    /**
     * 到"可生成陆地"边界的有符号距离（方块）。负值表示位于缓冲带或地图外。
     * <p>
     * 开启接缝/极线连续大陆时，边界带不再裁成海洋；接缝/极线外的镜像带
     * 被视作地图内，保证玩家在边界处看到的地形与包裹后的目标地形一致。
     */
    public double landRoom(double x, double z) {
        double canonicalX = canonicalX(x, z);
        double canonicalZ = canonicalZ(z);
        double edge;
        if (this.seamContinents) {
            // 原始 x 位于接缝镜像带内（含地图内）时视为陆地；更远处才裁成海洋。
            double distance = Math.abs(x) - seamX(canonicalZ);
            edge = distance <= Math.min(seamX(canonicalZ), mirrorBand()) ? Double.MAX_VALUE : -distance;
        } else {
            edge = seamX(canonicalZ) - Math.abs(canonicalX) - this.seamBuffer;
        }

        double pole;
        if (this.polarContinents) {
            // 原始 z 位于极线镜像带内（含地图内）时视为陆地。
            double distance = Math.abs(z - this.projection.equatorZ()) - this.projection.halfMeridian();
            pole = distance <= mirrorBand() ? Double.MAX_VALUE : -distance;
        } else {
            pole = playableHalfHeight() - Math.abs(canonicalZ - this.projection.equatorZ());
        }
        return Math.min(edge, pole);
    }

    /**
     * 掩码：0 = 纯海洋，1 = 完全陆地，中间值 = 软过渡。
     */
    public double mask(double x, double z) {
        double room = landRoom(x, z);
        if (room <= 0.0) {
            return 0.0;
        }
        if (room >= this.softEdgeWidth) {
            return 1.0;
        }
        double t = room / this.softEdgeWidth;
        return t * t * (3.0 - 2.0 * t);
    }

    /**
     * 地图外的目标密度：海床以下为固体，海床以上为流体。
     * 与 {@code finalDensity > 0 = 固体} 的原版约定一致。
     */
    public double oceanDensity(int y) {
        return y < this.oceanFloorY ? 1.0 : -1.0;
    }

    /**
     * 按掩码把原版密度混合到"平坦海洋"。
     */
    public double blendDensity(double mask, double vanillaDensity, int y) {
        if (mask >= 1.0) {
            return vanillaDensity;
        }
        double ocean = oceanDensity(y);
        if (mask <= 0.0) {
            return ocean;
        }
        return ocean + (vanillaDensity - ocean) * mask;
    }

    /** 区块内是否（部分）包含陆地。 */
    public boolean intersectsLand(ChunkPos pos) {
        int minX = pos.getMinBlockX();
        int minZ = pos.getMinBlockZ();
        for (int dx = 0; dx <= 16; dx += 8) {
            for (int dz = 0; dz <= 16; dz += 8) {
                if (landRoom(minX + dx, minZ + dz) > 0.0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 区块是否完全位于地图外（可以走"平坦海洋"捷径）。 */
    public boolean isFullyOutside(ChunkPos pos) {
        return !intersectsLand(pos);
    }

    /**
     * 是否允许在该区块放置结构（保留 {@link #structureMargin()} 余量）。
     * <p>
     * 结构仍然使用真实的接缝/极线距离，避免在边界处生成半个结构；
     * 连续大陆只影响地形与群系，不影响结构安全余量。
     */
    public boolean allowsStructures(ChunkPos pos) {
        return minStrictLandRoom(pos) > this.structureMargin;
    }

    /** 是否允许在该区块生成特征（树、矿脉等）。 */
    public boolean allowsDecoration(ChunkPos pos) {
        return intersectsLand(pos);
    }

    private double minStrictLandRoom(ChunkPos pos) {
        int minX = pos.getMinBlockX();
        int minZ = pos.getMinBlockZ();
        double min = Double.MAX_VALUE;
        for (int dx = 0; dx <= 16; dx += 8) {
            for (int dz = 0; dz <= 16; dz += 8) {
                min = Math.min(min, strictLandRoom(minX + dx, minZ + dz));
            }
        }
        return min;
    }

    private double strictLandRoom(double x, double z) {
        double edge = seamX(z) - Math.abs(x) - this.seamBuffer;
        double pole = playableHalfHeight() - Math.abs(z - this.projection.equatorZ());
        return Math.min(edge, pole);
    }

    // ------------------------------------------------------------------
    // 经纬度
    // ------------------------------------------------------------------

    public double latitudeAt(double z) {
        return this.projection.latitudeAtZ(z);
    }

    public double zAtLatitude(double latitude) {
        return this.projection.zAtLatitude(latitude);
    }

    public double longitudeAt(double x, double z) {
        return this.projection.longitudeAt(x, z);
    }

    public double xAtLongitude(double longitude, double z) {
        return this.projection.xAtLongitude(longitude, z);
    }

    // ------------------------------------------------------------------
    // 持久化
    // ------------------------------------------------------------------

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("format", FORMAT_VERSION);
        tag.putString("boundary", this.boundaryMode.name());
        tag.putDouble("halfMeridian", this.projection.halfMeridian());
        tag.putDouble("ratio", this.projection.widthToHeightRatio());
        tag.putDouble("equatorZ", this.projection.equatorZ());
        tag.putDouble("seamBuffer", this.seamBuffer);
        tag.putDouble("polarBuffer", this.polarBuffer);
        tag.putDouble("softEdge", this.softEdgeWidth);
        tag.putDouble("structureMargin", this.structureMargin);
        tag.putDouble("grace", this.meridianGrace);
        tag.putInt("oceanFloorY", this.oceanFloorY);
        tag.putString("fallbackBiome", this.fallbackBiome.toString());
        tag.putBoolean("seamContinents", this.seamContinents);
        tag.putBoolean("polarContinents", this.polarContinents);
        tag.putBoolean("latitudeClimate", this.latitudeClimate);
        tag.putDouble("latitudeClimateStrength", this.latitudeClimateStrength);
        tag.putBoolean("projectionScale", this.projectionScale);
        tag.putDouble("projectionScaleStrength", this.projectionScaleStrength);
        tag.putDouble("blendWidth", this.blendWidth);
        return tag;
    }

    @Nullable
    public static WorldShape load(CompoundTag tag) {
        try {
            BoundaryMode boundary = tag.contains("boundary")
                    ? BoundaryMode.valueOf(tag.getString("boundary"))
                    : BoundaryMode.OUTLINE;
            double halfMeridian = tag.getDouble("halfMeridian");
            double ratio = tag.contains("ratio") ? tag.getDouble("ratio") : 2.0;
            double equatorZ = tag.getDouble("equatorZ");
            EqualEarthProjection projection = new EqualEarthProjection(halfMeridian, ratio, equatorZ);
            ResourceLocation fallback = ResourceLocation.tryParse(tag.getString("fallbackBiome"));
            // 旧存档没有这些字段：连续性/气候/拉伸一律默认关闭，避免已生成区块错位。
            return new WorldShape(
                    boundary,
                    projection,
                    tag.getDouble("seamBuffer"),
                    tag.getDouble("polarBuffer"),
                    tag.getDouble("softEdge"),
                    tag.getDouble("structureMargin"),
                    tag.getDouble("grace"),
                    tag.getInt("oceanFloorY"),
                    fallback,
                    tag.getBoolean("seamContinents"),
                    tag.getBoolean("polarContinents"),
                    tag.getBoolean("latitudeClimate"),
                    tag.contains("latitudeClimateStrength") ? tag.getDouble("latitudeClimateStrength") : 1.0,
                    tag.getBoolean("projectionScale"),
                    tag.contains("projectionScaleStrength") ? tag.getDouble("projectionScaleStrength") : 1.0,
                    tag.contains("blendWidth") ? tag.getDouble("blendWidth") : DEFAULT_BLEND_WIDTH);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    public String describe() {
        return String.format(java.util.Locale.ROOT,
                "%s | H=%.0f | ratio=%.2f | equatorZ=%.0f | equatorWidth=%.0f | seamBuffer=%.0f | polarBuffer=%.0f"
                        + " | seamContinents=%s | polarContinents=%s | latitudeClimate=%s | projectionScale=%s",
                this.boundaryMode, this.projection.halfMeridian(), this.projection.widthToHeightRatio(),
                this.projection.equatorZ(), this.projection.equatorHalfWidth() * 2.0,
                this.seamBuffer, this.polarBuffer, this.seamContinents, this.polarContinents,
                this.latitudeClimate, this.projectionScale);
    }

    @Override
    public String toString() {
        return "WorldShape[" + describe() + "]";
    }
}
