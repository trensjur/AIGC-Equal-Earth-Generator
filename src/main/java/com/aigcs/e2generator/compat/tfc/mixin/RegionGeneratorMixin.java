package com.aigcs.e2generator.compat.tfc.mixin;

import com.aigcs.e2generator.compat.tfc.TfcPointAccess;
import com.aigcs.e2generator.compat.tfc.TfcShapeBridge;
import com.aigcs.e2generator.core.WorldShape;

import net.dries007.tfc.world.region.Region;
import net.dries007.tfc.world.region.RegionGenerator;
import net.dries007.tfc.world.region.RegionPartition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 用世界形状的掩码替换 TFC 的 {@code RegionGenerator#continentFactor}，
 * 并把极线/接缝镜像带内的 region 查询重定向到球面地图的规范坐标。
 * <p>
 * TFC 的 region 网格（128 方块）是气候、降雨、地形高度与群系的共同数据源。
 * 如果只对密度噪声做球面映射，极点外侧的方块仍会读取“地图外”的原始 region 点，
 * 与传送后的目标区块产生完全不同的群系和高度。这里在公开查询入口
 * {@code getOrCreateRegionPoint}/{@code getOrCreatePartitionPoint} 统一做坐标规范化，
 * 让源侧与目标侧看到同一份 region 数据。
 * <p>
 * 只在 TFC 安装时由 {@code TfcMixinPlugin} 应用；TFC 是 {@code compileOnly}
 * 依赖，核心 jar 不把 TFC 作为运行时依赖。
 */
@Mixin(targets = "net.dries007.tfc.world.region.RegionGenerator")
public abstract class RegionGeneratorMixin {

    @Unique
    private RegionGenerator spherical$self() {
        return (RegionGenerator) (Object) this;
    }

    @Shadow
    private RegionPartition getOrCreatePartition(int gridX, int gridZ) {
        throw new AssertionError("shadow");
    }

    @Inject(method = "continentFactor", at = @At("HEAD"), cancellable = true)
    private void spherical$continentFactor(Region.Point point, CallbackInfoReturnable<Float> cir) {
        if (!TfcShapeBridge.isEnabled() || !(point instanceof TfcPointAccess access)) {
            return;
        }
        WorldShape shape = TfcShapeBridge.shape();
        if (shape == null) {
            return;
        }
        cir.setReturnValue(TfcShapeBridge.continentFactor(access.spherical$gridX(), access.spherical$gridZ()));
    }

    /**
     * 源侧（极线/接缝外）查询 region 点时，改用规范网格坐标。
     * 返回的点仍带有 canonical x/z，因此后续读取的降雨、温度、高度、群系
     * 与目标侧完全一致。
     */
    @Inject(method = "getOrCreateRegionPoint", at = @At("HEAD"), cancellable = true, require = 0)
    private void spherical$canonicalRegionPoint(int gridX, int gridZ,
            CallbackInfoReturnable<Region.Point> cir) {
        WorldShape shape = TfcShapeBridge.shape();
        if (shape == null || !shape.needsSamplingWarp()) {
            return;
        }
        int canonicalX = TfcShapeBridge.canonicalGridX(gridX, gridZ);
        int canonicalZ = TfcShapeBridge.canonicalGridZ(gridX, gridZ);
        if (canonicalX == gridX && canonicalZ == gridZ) {
            return;
        }
        Region region = this.spherical$self().getOrCreateRegion(canonicalX, canonicalZ);
        Region.Point point = region.at(canonicalX, canonicalZ);
        if (point != null) {
            cir.setReturnValue(point);
        }
    }

    /** 河流分区同样使用规范坐标，避免跨极点时河流/海岸线突变。 */
    @Inject(method = "getOrCreatePartitionPoint", at = @At("HEAD"), cancellable = true, require = 0)
    private void spherical$canonicalPartitionPoint(int gridX, int gridZ,
            CallbackInfoReturnable<RegionPartition.Point> cir) {
        WorldShape shape = TfcShapeBridge.shape();
        if (shape == null || !shape.needsSamplingWarp()) {
            return;
        }
        int canonicalX = TfcShapeBridge.canonicalGridX(gridX, gridZ);
        int canonicalZ = TfcShapeBridge.canonicalGridZ(gridX, gridZ);
        if (canonicalX == gridX && canonicalZ == gridZ) {
            return;
        }
        RegionPartition partition = this.getOrCreatePartition(canonicalX, canonicalZ);
        if (partition.isIn(canonicalX, canonicalZ)) {
            cir.setReturnValue(partition.get(canonicalX, canonicalZ));
        }
    }
}
