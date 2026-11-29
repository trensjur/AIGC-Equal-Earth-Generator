package com.aigcs.e2generator.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.aigcs.e2generator.api.PlanetGeography;
import com.aigcs.e2generator.compat.ModCompat;
import com.aigcs.e2generator.compat.OptimizationCompat;
import com.aigcs.e2generator.compat.tfc.TfcClimateAdapter;
import com.aigcs.e2generator.compat.tfc.TfcLatitudeBridge;
import com.aigcs.e2generator.compat.tfc.TfcShapeBridge;
import com.aigcs.e2generator.compat.tfc.TfcSolarProbe;
import com.aigcs.e2generator.core.WorldShape;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * 星球信息 / 联动信息的统一格式化，供命令与首次进服提示复用。
 */
public final class PlanetInfo {

    private PlanetInfo() {
    }

    /** 简短摘要：半径、曲率、DH 建议值、气候与联动状态。 */
    public static List<Component> summary(ServerLevel level, WorldShape shape) {
        PlanetGeography geography = PlanetGeography.of(shape);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("e2generator.command.planet.radius",
                number(geography.radiusChunks(), "%.1f"),
                number(geography.radiusBlocks(), "%.0f"),
                number(geography.circumference(), "%.0f")));
        lines.add(Component.translatable("e2generator.command.planet.curvature",
                number(1.0 / Math.max(1.0, geography.radiusBlocks()), "%.3e"),
                number(geography.radiusBlocks(), "%.0f")));
        lines.add(Component.translatable("e2generator.command.planet.dh",
                number(OptimizationCompat.recommendedEarthCurveRatio(shape), "%.1f")));
        lines.add(Component.translatable("e2generator.command.planet.climate",
                state(shape.latitudeClimate()), state(tfcClimateActive(level, shape))));
        lines.add(Component.translatable("e2generator.command.planet.compat",
                detectedModsSummary(level)));
        return lines;
    }

    /** 详细的兼容 / 联动报告。 */
    public static List<Component> compatibility(ServerLevel level, WorldShape shape) {
        ModCompat.CompatReport report = ModCompat.report(level);
        List<String> mods = ModCompat.loadedKnownModNames();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("e2generator.command.compat.mods",
                mods.isEmpty() ? Component.translatable("e2generator.command.compat.none")
                        : Component.literal(String.join(", ", mods))));
        lines.add(Component.translatable("e2generator.command.compat.tfc",
                state(report.tfc()), state(tfcClimateActive(level, shape)),
                state(shape != null && shape.latitudeClimate())));
        lines.add(Component.translatable("e2generator.command.compat.linked",
                state(report.m4cne()), state(TfcLatitudeBridge.isActive())));
        if (report.tfc()) {
            String solar = tfcSolarStatus();
            if (solar != null) {
                lines.add(Component.translatable("e2generator.command.compat.solar", solar));
            }
        }
        lines.add(Component.translatable("e2generator.command.compat.optimization",
                state(report.fastNoise()), state(report.c2me()), state(report.distantHorizons())));
        lines.add(Component.translatable("e2generator.command.compat.datapacks",
                report.worldgenResourceCount(),
                report.worldgenNamespaces().isEmpty() ? "-" : String.join(", ", report.worldgenNamespaces())));
        lines.add(Component.translatable("e2generator.command.compat.fallback"));
        return lines;
    }

    private static Component detectedModsSummary(ServerLevel level) {
        ModCompat.CompatReport report = ModCompat.report(level);
        List<String> names = new ArrayList<>();
        if (report.tfc()) {
            names.add("TFC");
        }
        if (report.fastNoise()) {
            names.add("FastNoise");
        }
        if (report.c2me()) {
            names.add("C2ME");
        }
        if (report.distantHorizons()) {
            names.add("DH");
        }
        if (report.adAstra()) {
            names.add("Ad Astra");
        }
        if (report.tectonic()) {
            names.add("Tectonic");
        }
        if (report.biomesWeveGone()) {
            names.add("BWG");
        }
        if (report.epicTerrain()) {
            names.add("Epic Terrain");
        }
        if (report.m4cne()) {
            names.add("M4CnE");
        }
        return names.isEmpty()
                ? Component.translatable("e2generator.command.compat.none")
                : Component.literal(String.join(", ", names));
    }

    private static boolean tfcClimateActive(ServerLevel level, WorldShape shape) {
        if (shape == null || !TfcShapeBridge.isTfcGenerator(level.getChunkSource().getGenerator())) {
            return false;
        }
        return TfcClimateAdapter.isActive(shape);
    }

    /** TFC 太阳纬度探针；TFC 未安装或类缺失时安全回退（不输出该行）。 */
    private static String tfcSolarStatus() {
        try {
            return TfcSolarProbe.describe();
        } catch (Throwable throwable) {
            return throwable.getClass().getSimpleName();
        }
    }

    private static Component state(boolean enabled) {
        return Component.translatable(enabled
                ? "e2generator.common.enabled"
                : "e2generator.common.disabled");
    }

    private static String number(double value, String pattern) {
        return String.format(Locale.ROOT, pattern, value);
    }
}
