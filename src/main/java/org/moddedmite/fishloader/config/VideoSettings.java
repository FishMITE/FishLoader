package org.moddedmite.fishloader.config;

import net.xiaoyu233.fml.config.ConfigValue;
import net.xiaoyu233.fml.config.ModConfig;
import net.xiaoyu233.fml.config.ValueCodec;

/** Shared by the client bootstrap and optional modules. Defining the handles performs no file I/O. */
public final class VideoSettings {
    public static final int VERSION = 1;
    public static final ModConfig VIDEO = ModConfig.create("fish-video.json", VERSION);
    public static final ConfigValue<Integer> FPS_LIMIT = VIDEO.define("fpsLimit", 120, ValueCodec.INT);
    public static final ConfigValue<Boolean> VULKAN = option("preferVulkan", true);
    public static final ConfigValue<Boolean> BATCH = option("terrainBatch", false);
    public static final ConfigValue<Boolean> BUDGET = option("terrainBudget", false);
    public static final ConfigValue<Boolean> METAL = option("macPresenter", false);

    public static final ConfigValue<String> RT_MODE = VIDEO.define("rtMode", "off", ValueCodec.STRING).requiresRestart();
    public static final ConfigValue<Integer> RT_RENDER_SCALE = VIDEO.define("rtRenderScale", 100, ValueCodec.intRange(50, 100)).requiresRestart();
    public static final ConfigValue<Boolean> RT_TAA = option("rtTaa", false);
    public static final ConfigValue<Boolean> RT_TEMPORAL_UPSCALE = option("rtTemporalUpscale", false);
    public static final ConfigValue<Boolean> RT_SUN_SHAFTS = option("rtSunShafts", true);
    public static final ConfigValue<Boolean> RT_WATER_OPTICS = option("rtWaterOptics", true);
    public static final ConfigValue<Boolean> RT_REFRACTION = option("rtRefraction", true);
    public static final ConfigValue<Boolean> RT_CAUSTICS = option("rtCaustics", true);
    public static final ConfigValue<Boolean> RT_MATERIALS = option("rtMaterials", true);
    public static final ConfigValue<Boolean> RT_MATERIAL_MAPS = option("rtMaterialMaps", true);
    public static final ConfigValue<Boolean> RT_ROUGH_REFLECTIONS = option("rtRoughReflections", false);
    public static final ConfigValue<Boolean> RT_REFLECTION_HISTORY = option("rtReflectionHistory", true);
    public static final ConfigValue<Boolean> RT_FOLIAGE = option("rtFoliage", true);
    public static final ConfigValue<Boolean> RT_WIND = option("rtWind", true);
    public static final ConfigValue<Boolean> RT_CONTACT_SHADOWS = option("rtContactShadows", true);
    public static final ConfigValue<Boolean> RT_FOLIAGE_AA = option("rtFoliageAa", true);
    public static final ConfigValue<Boolean> RT_SPATIAL_LIGHTS = option("rtSpatialLights", true);
    public static final ConfigValue<Boolean> RT_PROBES = option("rtProbes", true);
    public static final ConfigValue<Boolean> RT_SECOND_BOUNCE = option("rtSecondBounce", true);
    public static final ConfigValue<Boolean> RT_SKY_TRANSPORT = option("rtSkyTransport", false);
    public static final ConfigValue<Boolean> RT_NEAR_PROBES = option("rtNearProbes", false);
    public static final ConfigValue<Boolean> RT_NEAR_AO = option("rtNearAo", false);
    public static final ConfigValue<Boolean> RT_THIRD_BOUNCE = option("rtThirdBounce", false);
    public static final ConfigValue<Boolean> RT_DEEP_BOUNCE = option("rtDeepBounce", false);
    public static final ConfigValue<Boolean> RT_SPLIT_DENOISE = option("rtSplitDenoise", false);
    public static final ConfigValue<Boolean> RT_FAST_PROBES = option("rtFastProbes", false);
    public static final ConfigValue<Boolean> RT_SUBCELL_PROBES = option("rtSubcellProbes", false);
    public static final ConfigValue<Boolean> RT_ADAPTIVE_PROBES = option("rtAdaptiveProbes", false);
    public static final ConfigValue<Boolean> RT_EXPOSURE_RAMP = option("rtExposureRamp", true);
    public static final ConfigValue<Boolean> RT_HIGHLIGHT_COMPRESSION = option("rtHighlightCompression", true);
    public static final ConfigValue<Boolean> RT_RESERVOIRS = option("rtReservoirs", false);

    private VideoSettings() {}

    private static ConfigValue<Boolean> option(String key, boolean initial) {
        return VIDEO.define(key, initial, ValueCodec.BOOLEAN).requiresRestart();
    }
}
