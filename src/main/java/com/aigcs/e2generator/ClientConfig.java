package com.aigcs.e2generator;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 客户端配置：F3 调试信息与天空/环境视觉效果，不影响服务端逻辑。
 */
public class ClientConfig {

        private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

        public static final ModConfigSpec.BooleanValue SHOW_DEBUG_COORDINATES = BUILDER
                        .comment("Show latitude / longitude / altitude under the F3 XYZ line when a spherical shape is available.")
                        .define("showDebugCoordinates", true);

        public static final ModConfigSpec.BooleanValue SHOW_DECIMALS = BUILDER
                        .comment("Show three decimals instead of whole degrees in the F3 coordinate line.")
                        .define("showDecimals", true);

        // ------------------------------------------------------------------
        // 0.9.6 天空 / 环境
        // ------------------------------------------------------------------

        public static final ModConfigSpec.BooleanValue SKY_TILT_ENABLED = BUILDER
                        .comment("Enable the additional sun/moon orbital tilt.")
                        .define("skyTiltEnabled", true);

        public static final ModConfigSpec.BooleanValue SKY_TILT_AUTO = BUILDER
                        .comment("Derive the tilt from the player's latitude (spherical worlds) or dimension position.",
                                        "When false, skyManualTilt is used instead.")
                        .define("skyTiltAuto", true);

        public static final ModConfigSpec.DoubleValue SKY_TILT_STRENGTH = BUILDER
                        .comment("Multiplier applied to the automatic tilt. 1.0 means tilt = latitude in degrees.")
                        .defineInRange("skyTiltStrength", 1.0, -2.0, 2.0);

        public static final ModConfigSpec.DoubleValue SKY_MANUAL_TILT = BUILDER
                        .comment("Fixed sun/moon tilt in degrees when skyTiltAuto is false.")
                        .defineInRange("skyManualTilt", 0.0, -90.0, 90.0);

        public static final ModConfigSpec.DoubleValue SUN_TEXTURE_SCALE = BUILDER
                        .comment("Rendered size multiplier for sun textures (vanilla and supported mods).")
                        .defineInRange("sunTextureScale", 1.0, 0.25, 4.0);

        public static final ModConfigSpec.DoubleValue MOON_TEXTURE_SCALE = BUILDER
                        .comment("Rendered size multiplier for moon textures (vanilla and supported mods).")
                        .defineInRange("moonTextureScale", 1.0, 0.25, 4.0);

        public static final ModConfigSpec.DoubleValue CELESTIAL_TEXTURE_SCALE = BUILDER
                        .comment("Rendered size multiplier for other celestial bodies added by mods (e.g. Ad Astra planets).")
                        .defineInRange("celestialTextureScale", 1.0, 0.1, 4.0);

        public static final ModConfigSpec.BooleanValue AD_ASTRA_COMPAT = BUILDER
                        .comment("Apply tilt and texture scale to Ad Astra's custom sky renderer when it is installed.")
                        .define("adAstraCompatibility", true);

        // ------------------------------------------------------------------
        // 0.9.8 独立日月轨道 / 食象
        // ------------------------------------------------------------------

        public static final ModConfigSpec.BooleanValue INDEPENDENT_CELESTIAL_ORBITS = BUILDER
                        .comment("Render the sun and moon on independent orbital cycles instead of keeping them opposite each other.")
                        .define("independentCelestialOrbits", true);

        public static final ModConfigSpec.DoubleValue MOON_ORBIT_DAYS = BUILDER
                        .comment("Minecraft days for one moon orbit. 8 matches the vanilla moon-phase cycle.")
                        .defineInRange("moonOrbitDays", 8.0, 1.0, 365.0);

        public static final ModConfigSpec.BooleanValue ECLIPSE_EFFECTS = BUILDER
                        .comment("Draw a dark moon shadow during a solar eclipse and tint the moon red during a lunar eclipse.")
                        .define("eclipseEffects", true);

        static final ModConfigSpec SPEC = BUILDER.build();

        private ClientConfig() {
        }

        /** 把当前客户端配置写回 e2generator-client.toml。 */
        public static void save() {
                SPEC.save();
        }
}
