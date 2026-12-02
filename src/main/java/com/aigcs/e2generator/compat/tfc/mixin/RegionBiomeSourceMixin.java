package com.aigcs.e2generator.compat.tfc.mixin;

import com.aigcs.e2generator.compat.tfc.TfcShapeBridge;
import com.aigcs.e2generator.core.WorldShape;

import net.dries007.tfc.world.biome.BiomeExtension;
import net.dries007.tfc.world.biome.RegionBiomeSource;
import net.dries007.tfc.world.region.RegionPartition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TFC 群系层坐标规范化。
 * <p>
 * {@link RegionBiomeSource} 直接按原始 quart / 方块坐标查询群系层与河流分区。
 * 在极线外侧的镜像带内，这会得到与传送目标完全不同的群系（例如源侧是冰盖、
 * 目标侧是深海）。这里把查询坐标先投射到球面地图的规范位置，使极点两侧的
 * 群系、海岸与河流保持连续。
 * <p>
 * 只在 TFC 安装时由 {@code TfcMixinPlugin} 应用。
 */
@Mixin(targets = "net.dries007.tfc.world.biome.RegionBiomeSource")
public abstract class RegionBiomeSourceMixin {

    /**
     * 规范化查询可能被重入（例如群系层在生成时又查询群系）。一旦已经进入
     * 规范化路径，就直接放行原坐标，避免极线镜像与接缝镜像在镜像带外互相
     * 振荡导致栈溢出。
     */
    @Unique
    private static final ThreadLocal<Boolean> spherical$canonicalizing = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Inject(method = "getBiomeExtensionNoRiver", at = @At("HEAD"), cancellable = true, require = 0)
    private void spherical$canonicalBiome(int quartX, int quartZ,
            CallbackInfoReturnable<BiomeExtension> cir) {
        WorldShape shape = TfcShapeBridge.shape();
        if (shape == null || !shape.needsSamplingWarp() || spherical$canonicalizing.get()) {
            return;
        }
        int blockX = (quartX << 2) + 2;
        int blockZ = (quartZ << 2) + 2;
        // 镜像带之外不重映射：canonicalZ 不会反射，canonicalX 却会平移半个地图，
        // 反复调用会来回振荡。地图外由掩码/兜底海洋处理。
        if (Math.abs(blockZ - shape.equatorZ()) > shape.halfMeridian() + shape.mirrorBand()) {
            return;
        }
        int canonicalX = (int) Math.round(shape.canonicalX(blockX, blockZ)) >> 2;
        int canonicalZ = (int) Math.round(shape.canonicalZ(blockZ)) >> 2;
        if (canonicalX == quartX && canonicalZ == quartZ) {
            return;
        }
        RegionBiomeSource self = (RegionBiomeSource) (Object) this;
        spherical$canonicalizing.set(Boolean.TRUE);
        try {
            cir.setReturnValue(self.getBiomeExtensionNoRiver(canonicalX, canonicalZ));
        } finally {
            spherical$canonicalizing.set(Boolean.FALSE);
        }
    }

    /** 河流分区使用方块坐标，同样重定向到规范位置。 */
    @Inject(method = "getPartition", at = @At("HEAD"), cancellable = true, require = 0)
    private void spherical$canonicalPartition(int blockX, int blockZ,
            CallbackInfoReturnable<RegionPartition.Point> cir) {
        WorldShape shape = TfcShapeBridge.shape();
        if (shape == null || !shape.needsSamplingWarp() || spherical$canonicalizing.get()) {
            return;
        }
        if (Math.abs(blockZ - shape.equatorZ()) > shape.halfMeridian() + shape.mirrorBand()) {
            return;
        }
        int canonicalX = (int) Math.round(shape.canonicalX(blockX, blockZ));
        int canonicalZ = (int) Math.round(shape.canonicalZ(blockZ));
        if (canonicalX == blockX && canonicalZ == blockZ) {
            return;
        }
        RegionBiomeSource self = (RegionBiomeSource) (Object) this;
        spherical$canonicalizing.set(Boolean.TRUE);
        try {
            cir.setReturnValue(self.getPartition(canonicalX, canonicalZ));
        } finally {
            spherical$canonicalizing.set(Boolean.FALSE);
        }
    }
}
