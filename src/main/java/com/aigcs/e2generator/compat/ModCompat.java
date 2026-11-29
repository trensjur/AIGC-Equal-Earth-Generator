package com.aigcs.e2generator.compat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

/**
 * 通用模组 / 数据包联动检测。
 * <p>
 * 这里只读取 {@link ModList} 与资源管理器，不引用任何可选模组的类型，
 * 因此即使实例里没有安装对应模组、或者安装的是未列出的其它世界生成模组，
 * 本模组也能正常加载。所有检测失败都会退化为 {@code false}，不会中断世界生成。
 */
public final class ModCompat {

    public static final String TFC_MODID = "tfc";
    public static final String FAST_NOISE_MODID = "zfastnoise";
    public static final String C2ME_MODID = "c2me";
    public static final String DISTANT_HORIZONS_MODID = "distanthorizons";
    public static final String AD_ASTRA_MODID = "ad_astra";
    public static final String TECTONIC_MODID = "tectonic";
    public static final String BIOMES_WEVE_GONE_MODID = "biomeswevegone";
    public static final String EPIC_TERRAIN_MODID = "epicterrain";
    /** 联动模组：AIGC's Manager For Chunks And Entities。 */
    public static final String M4CNE_MODID = "m4cne";

    /** 已知联动模组及其候选 mod id（兼容不同分发版本的命名）。 */
    private static final List<KnownMod> KNOWN_MODS = List.of(
            new KnownMod("TerraFirmaCraft", TFC_MODID),
            new KnownMod("FastNoise", FAST_NOISE_MODID, "fastnoise"),
            new KnownMod("C2ME", C2ME_MODID),
            new KnownMod("Distant Horizons", DISTANT_HORIZONS_MODID),
            new KnownMod("Ad Astra", AD_ASTRA_MODID, "adastra"),
            new KnownMod("Tectonic", TECTONIC_MODID),
            new KnownMod("Oh The Biomes We've Gone", BIOMES_WEVE_GONE_MODID, "biomes_o_plenty"),
            new KnownMod("Epic Terrain", EPIC_TERRAIN_MODID, "epic_terrain", "epicterrain"),
            new KnownMod("AIGC's M4CnE (linked)", M4CNE_MODID));

    private ModCompat() {
    }

    public static boolean isLoaded(String modId) {
        try {
            ModList modList = ModList.get();
            return modList != null && modList.isLoaded(modId);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public static boolean isAnyLoaded(String... modIds) {
        for (String modId : modIds) {
            if (isLoaded(modId)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isTfcLoaded() {
        return isLoaded(TFC_MODID);
    }

    public static boolean isFastNoiseLoaded() {
        return isAnyLoaded(FAST_NOISE_MODID, "fastnoise");
    }

    public static boolean isC2meLoaded() {
        return isLoaded(C2ME_MODID);
    }

    public static boolean isDistantHorizonsLoaded() {
        return isLoaded(DISTANT_HORIZONS_MODID);
    }

    public static boolean isAdAstraLoaded() {
        return isAnyLoaded(AD_ASTRA_MODID, "adastra");
    }

    public static boolean isTectonicLoaded() {
        return isLoaded(TECTONIC_MODID);
    }

    public static boolean isBiomesWeveGoneLoaded() {
        return isAnyLoaded(BIOMES_WEVE_GONE_MODID, "biomes_o_plenty");
    }

    public static boolean isEpicTerrainLoaded() {
        return isAnyLoaded(EPIC_TERRAIN_MODID, "epic_terrain", "epicterrain");
    }

    /** 联动模组 AIGC's Manager For Chunks And Entities 是否已安装。 */
    public static boolean isM4cneLoaded() {
        return isLoaded(M4CNE_MODID);
    }

    /** 已加载的已知联动模组显示名，用于命令输出。 */
    public static List<String> loadedKnownModNames() {
        List<String> names = new ArrayList<>();
        for (KnownMod mod : KNOWN_MODS) {
            if (isAnyLoaded(mod.modIds())) {
                names.add(mod.displayName());
            }
        }
        return names;
    }

    /**
     * 采集当前实例的联动状态。数据包部分只统计 {@code worldgen} 命名空间，
     * 不解析具体 JSON，因此不会因为未知数据包格式而失败。
     */
    public static CompatReport report(@Nullable ServerLevel level) {
        int worldgenCount = 0;
        List<String> namespaces = List.of();
        if (level != null) {
            try {
                Map<ResourceLocation, ?> resources = level.getServer().getResourceManager()
                        .listResources("worldgen", location -> true);
                worldgenCount = resources.size();
                Set<String> unique = new LinkedHashSet<>();
                for (ResourceLocation location : resources.keySet()) {
                    unique.add(location.getNamespace());
                }
                namespaces = List.copyOf(unique);
            } catch (RuntimeException ignored) {
                // 数据包管理器尚未就绪或某个数据包损坏时，不影响世界运行。
            }
        }
        return new CompatReport(
                isTfcLoaded(),
                isFastNoiseLoaded(),
                isC2meLoaded(),
                isDistantHorizonsLoaded(),
                isAdAstraLoaded(),
                isTectonicLoaded(),
                isBiomesWeveGoneLoaded(),
                isEpicTerrainLoaded(),
                isM4cneLoaded(),
                worldgenCount,
                namespaces);
    }

    public record CompatReport(
            boolean tfc,
            boolean fastNoise,
            boolean c2me,
            boolean distantHorizons,
            boolean adAstra,
            boolean tectonic,
            boolean biomesWeveGone,
            boolean epicTerrain,
            boolean m4cne,
            int worldgenResourceCount,
            List<String> worldgenNamespaces) {

        public boolean anyKnownMod() {
            return this.tfc || this.fastNoise || this.c2me || this.distantHorizons
                    || this.adAstra || this.tectonic || this.biomesWeveGone || this.epicTerrain
                    || this.m4cne;
        }
    }

    private record KnownMod(String displayName, String... modIds) {
    }
}
