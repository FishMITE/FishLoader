package net.xiaoyu233.fml.config;

import com.google.gson.JsonPrimitive;
import net.xiaoyu233.fml.FishLoader;
import net.xiaoyu233.fml.util.Constants;
import org.moddedmite.fishloader.config.VideoSettings;

import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.moddedmite.fishloader.config.VideoSettings.VIDEO;

/** Client settings read before the transformer and LWJGL select their backends. */
public enum VideoOption {
    VULKAN(VideoSettings.VULKAN, "fish.renderer", false, "renderer"),
    BATCH(VideoSettings.BATCH, "fish.vulkan.terrainBatch", false, "batch"),
    BUDGET(VideoSettings.BUDGET, "fish.vulkan.terrainBudget", false, "budget"),
    METAL(VideoSettings.METAL, "fish.vulkan.macPresenter", false, "metal"),

    RT_TAA(VideoSettings.RT_TAA, "fish.rt.taa", true, "rt.taa"),
    RT_TEMPORAL_UPSCALE(VideoSettings.RT_TEMPORAL_UPSCALE, "fish.rt.temporalUpscale", true, "rt.temporal_upscale"),
    RT_SUN_SHAFTS(VideoSettings.RT_SUN_SHAFTS, "fish.rt.sunShafts", true, "rt.sun_shafts"),
    RT_WATER_OPTICS(VideoSettings.RT_WATER_OPTICS, "fish.rt.waterOptics", true, "rt.water_optics"),
    RT_REFRACTION(VideoSettings.RT_REFRACTION, "fish.rt.refraction", true, "rt.refraction"),
    RT_CAUSTICS(VideoSettings.RT_CAUSTICS, "fish.rt.caustics", true, "rt.caustics"),
    RT_MATERIALS(VideoSettings.RT_MATERIALS, "fish.rt.materials", true, "rt.materials"),
    RT_MATERIAL_MAPS(VideoSettings.RT_MATERIAL_MAPS, "fish.rt.materialMaps", true, "rt.material_maps"),
    RT_ROUGH_REFLECTIONS(VideoSettings.RT_ROUGH_REFLECTIONS, "fish.rt.roughReflections", true, "rt.rough_reflections"),
    RT_REFLECTION_HISTORY(VideoSettings.RT_REFLECTION_HISTORY, "fish.rt.reflectionHistory", true, "rt.reflection_history"),
    RT_FOLIAGE(VideoSettings.RT_FOLIAGE, "fish.rt.foliage", true, "rt.foliage"),
    RT_WIND(VideoSettings.RT_WIND, "fish.rt.wind", true, "rt.wind"),
    RT_CONTACT_SHADOWS(VideoSettings.RT_CONTACT_SHADOWS, "fish.rt.contactShadows", true, "rt.contact_shadows"),
    RT_FOLIAGE_AA(VideoSettings.RT_FOLIAGE_AA, "fish.rt.foliageAA", true, "rt.foliage_aa"),
    RT_SPATIAL_LIGHTS(VideoSettings.RT_SPATIAL_LIGHTS, "fish.rt.spatialLights", true, "rt.spatial_lights"),
    RT_PROBES(VideoSettings.RT_PROBES, "fish.rt.probes", true, "rt.probes"),
    RT_SECOND_BOUNCE(VideoSettings.RT_SECOND_BOUNCE, "fish.rt.secondBounce", true, "rt.second_bounce"),
    RT_SKY_TRANSPORT(VideoSettings.RT_SKY_TRANSPORT, "fish.rt.skyTransport", true, "rt.sky_transport"),
    RT_NEAR_PROBES(VideoSettings.RT_NEAR_PROBES, "fish.rt.nearProbes", true, "rt.near_probes"),
    RT_NEAR_AO(VideoSettings.RT_NEAR_AO, "fish.rt.nearAO", true, "rt.near_ao"),
    RT_THIRD_BOUNCE(VideoSettings.RT_THIRD_BOUNCE, "fish.rt.thirdBounce", true, "rt.third_bounce"),
    RT_DEEP_BOUNCE(VideoSettings.RT_DEEP_BOUNCE, "fish.rt.deepBounce", true, "rt.deep_bounce"),
    RT_SPLIT_DENOISE(VideoSettings.RT_SPLIT_DENOISE, "fish.rt.splitDenoise", true, "rt.split_denoise"),
    RT_FAST_PROBES(VideoSettings.RT_FAST_PROBES, "fish.rt.fastProbes", true, "rt.fast_probes"),
    RT_SUBCELL_PROBES(VideoSettings.RT_SUBCELL_PROBES, "fish.rt.subcellProbes", true, "rt.subcell_probes"),
    RT_ADAPTIVE_PROBES(VideoSettings.RT_ADAPTIVE_PROBES, "fish.rt.adaptiveProbes", true, "rt.adaptive_probes"),
    RT_EXPOSURE_RAMP(VideoSettings.RT_EXPOSURE_RAMP, "fish.rt.exposureRamp", true, "rt.exposure_ramp"),
    RT_HIGHLIGHT_COMPRESSION(VideoSettings.RT_HIGHLIGHT_COMPRESSION, "fish.rt.highlightCompression", true, "rt.highlight_compression"),
    RT_RESERVOIRS(VideoSettings.RT_RESERVOIRS, "fish.rt.reservoirs", true, "rt.reservoirs");

    private static final String RT_MODE_PROPERTY = "fish.rt.mode";
    private static final String RT_SCALE_PROPERTY = "fish.rt.renderScale";
    private static final String RT_MODE_OVERRIDE = System.getProperty(RT_MODE_PROPERTY);
    private static final String RT_SCALE_OVERRIDE = System.getProperty(RT_SCALE_PROPERTY);
    private static final List<VideoOption> RT_OPTIONS = Arrays.stream(values()).filter(o -> o.rayTracing).toList();

    private final ConfigValue<Boolean> setting;
    private final String property;
    private final boolean rayTracing;
    private final String key;
    private final String override;

    VideoOption(ConfigValue<Boolean> setting, String property, boolean rayTracing, String key) {
        this.setting = setting;
        this.property = property;
        this.rayTracing = rayTracing;
        this.key = key;
        // The launch-only offscreen comparison and the Metal overlay share one presentation path.
        boolean copy = property.equals("fish.vulkan.macPresenter") && Boolean.getBoolean("fish.vulkan.offscreen")
                && System.getProperty(property) == null;
        override = copy ? "false" : System.getProperty(property);
    }

    public static void initialize() {
        // Register restart-only settings before migration can load the registry.
        boolean windows = RtxOption.WINDOWS;
        migrateFrameLimit();
        // No second editor for settings owned by the video screen.
        VIDEO.reload();
        for (VideoOption option : values()) {
            if (!option.rayTracing && !option.locked() && option.setting.get()) {
                // The menu must always leave a path back to OpenGL on an unsupported device.
                System.setProperty(option.property, option == VULKAN ? "auto" : "true");
            }
        }
        boolean vulkanRequested = VULKAN.requested();
        String mode = rtModeRequested();
        if (!rtModeLocked() && vulkanRequested && !"off".equals(mode)) {
            System.setProperty(RT_MODE_PROPERTY, mode);
        }
        if (windows && vulkanRequested && "rtx".equals(mode)) RtxOption.publish();
        if (vulkanRequested && "cinematic".equals(mode)) {
            if (!rtScaleLocked()) {
                int scale = rtScaleRequested();
                if (scale != 100) {
                    System.setProperty(RT_SCALE_PROPERTY, String.format(Locale.ROOT, "%.2f", scale / 100.0f));
                }
            }
            for (VideoOption option : RT_OPTIONS) {
                if (!option.locked()) {
                    System.setProperty(option.property, Boolean.toString(option.setting.get()));
                }
            }
        }
    }

    private static void migrateFrameLimit() {
        var path = LoaderConfig.INSTANCE.path();
        try {
            var loader = ConfigFile.read(path);
            if (loader.has("config_version") && ValueCodec.INT.decode(loader.get("config_version")) > Constants.FML_CONFIG_VERSION) return;
            if (!loader.has("Client") || !loader.get("Client").isJsonObject()) return;
            var client = loader.getAsJsonObject("Client");
            var old = client.get("fpsLimit");
            if (old == null) return;
            var video = ConfigFile.read(VIDEO.path());
            if (video.has("config_version") && ValueCodec.INT.decode(video.get("config_version")) > VideoSettings.VERSION) return;
            // Validate and commit the destination before retiring the old key.
            if (!video.has("fpsLimit")) {
                var value = old.isJsonObject() ? old.getAsJsonObject().get("value") : old;
                VIDEO.save(VideoSettings.FPS_LIMIT, ValueCodec.INT.decode(value));
            } else if (!VIDEO.reload().successful()) return;
            client.remove("fpsLimit");
            if (client.isEmpty() || client.size() == 1 && client.has("_comment")) loader.remove("Client");
            ConfigFile.write(path, loader);
        } catch (IOException | RuntimeException e) {
            FishLoader.LOGGER.warn("Keeping previous frame limit configuration", e);
        }
    }

    public boolean locked() { return override != null; }

    public boolean isRayTracing() { return rayTracing; }

    public String key() { return key; }

    public static List<VideoOption> rayTracingOptions() { return RT_OPTIONS; }

    public static boolean forcedVulkan() {
        return VULKAN.locked() && VULKAN.override.strip().equalsIgnoreCase("vulkan");
    }

    public boolean requested() {
        if (!locked()) return setting.get();
        if (this == VULKAN) return !override.strip().equalsIgnoreCase("opengl");
        return setting.defaultValue()
                ? !"false".equalsIgnoreCase(override.strip())
                : Boolean.parseBoolean(override.strip());
    }

    public boolean available(Set<VideoOption> draft, String rtMode, int rtScale) {
        if (!rayTracing) return this == VULKAN || draft.contains(VULKAN);
        if (!draft.contains(VULKAN) || !"cinematic".equalsIgnoreCase(rtMode)) return false;
        return switch (this) {
            case RT_TEMPORAL_UPSCALE -> draft.contains(RT_TAA) && rtScale < 100;
            case RT_REFRACTION, RT_CAUSTICS -> draft.contains(RT_WATER_OPTICS);
            case RT_MATERIAL_MAPS, RT_ROUGH_REFLECTIONS, RT_REFLECTION_HISTORY -> draft.contains(RT_MATERIALS);
            case RT_WIND, RT_CONTACT_SHADOWS, RT_FOLIAGE_AA -> draft.contains(RT_FOLIAGE);
            case RT_PROBES, RT_RESERVOIRS -> draft.contains(RT_SPATIAL_LIGHTS);
            case RT_SECOND_BOUNCE -> draft.contains(RT_SPATIAL_LIGHTS) && draft.contains(RT_PROBES);
            case RT_NEAR_PROBES, RT_FAST_PROBES -> draft.contains(RT_SPATIAL_LIGHTS)
                    && draft.contains(RT_PROBES) && draft.contains(RT_SKY_TRANSPORT);
            case RT_NEAR_AO -> RT_NEAR_PROBES.available(draft, rtMode, rtScale) && draft.contains(RT_NEAR_PROBES);
            case RT_SUBCELL_PROBES -> RT_NEAR_AO.available(draft, rtMode, rtScale) && draft.contains(RT_NEAR_AO);
            case RT_ADAPTIVE_PROBES -> RT_SUBCELL_PROBES.available(draft, rtMode, rtScale) && draft.contains(RT_SUBCELL_PROBES);
            case RT_SPLIT_DENOISE -> draft.contains(RT_SKY_TRANSPORT) && draft.contains(RT_SPATIAL_LIGHTS);
            case RT_THIRD_BOUNCE -> draft.contains(RT_SKY_TRANSPORT) && draft.contains(RT_SPATIAL_LIGHTS)
                    && draft.contains(RT_PROBES) && draft.contains(RT_SECOND_BOUNCE);
            case RT_DEEP_BOUNCE -> RT_THIRD_BOUNCE.available(draft, rtMode, rtScale) && draft.contains(RT_THIRD_BOUNCE);
            default -> true;
        };
    }

    public static boolean rtModeLocked() { return RT_MODE_OVERRIDE != null; }

    public static String rtModeSaved() {
        return rtModeLocked() ? normalizeRtMode(RT_MODE_OVERRIDE) : normalizeRtMode(VideoSettings.RT_MODE.savedValue());
    }

    public static String rtModeDefault() {
        return rtModeLocked() ? rtModeSaved() : normalizeRtMode(VideoSettings.RT_MODE.defaultValue());
    }

    public static String rtModeRequested() {
        return rtModeLocked() ? normalizeRtMode(RT_MODE_OVERRIDE) : normalizeRtMode(VideoSettings.RT_MODE.get());
    }

    public static boolean rtScaleLocked() { return RT_SCALE_OVERRIDE != null; }

    public static int rtScaleSaved() {
        return rtScaleLocked() ? parseScalePercent(RT_SCALE_OVERRIDE) : VideoSettings.RT_RENDER_SCALE.savedValue();
    }

    public static int rtScaleDefault() {
        return rtScaleLocked() ? rtScaleSaved() : VideoSettings.RT_RENDER_SCALE.defaultValue();
    }

    public static int rtScaleRequested() {
        return rtScaleLocked() ? parseScalePercent(RT_SCALE_OVERRIDE) : VideoSettings.RT_RENDER_SCALE.get();
    }

    private static String normalizeRtMode(String mode) {
        return normalizeRtMode(mode, RtxOption.INSTALLED);
    }

    static String normalizeRtMode(String mode, boolean installed) {
        if (mode == null) return "off";
        String trimmed = mode.strip().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() || (!installed && "rtx".equals(trimmed)) ? "off" : trimmed;
    }

    private static int parseScalePercent(String value) {
        try {
            float parsed = Float.parseFloat(value.strip());
            if (parsed >= 0.5f && parsed <= 1.0f) return Math.round(parsed * 100.0f);
        } catch (RuntimeException ignored) {}
        return 100;
    }

    public static EnumSet<VideoOption> saved() {
        return selection(false);
    }

    public static EnumSet<VideoOption> defaults() {
        return selection(true);
    }

    private static EnumSet<VideoOption> selection(boolean defaults) {
        var result = EnumSet.noneOf(VideoOption.class);
        for (VideoOption option : values()) {
            boolean enabled = defaults ? option.setting.defaultValue() : option.setting.savedValue();
            if (option.locked() ? option.requested() : enabled) result.add(option);
        }
        return result;
    }

    public static void save(Set<VideoOption> enabled, int cap) throws IOException {
        save(enabled, cap, rtModeSaved(), rtScaleSaved());
    }

    public static void save(Set<VideoOption> enabled, int cap, String rtMode, int rtScale) throws IOException {
        save(enabled,cap,rtMode,rtScale,null);
    }

    public static void save(Set<VideoOption> enabled, int cap, String rtMode, int rtScale,
                            java.util.Map<RtxOption,String> rtx) throws IOException {
        var edits = new LinkedHashMap<ConfigEntry<?>, com.google.gson.JsonElement>();
        if (RtxOption.INSTALLED && rtx != null) RtxOption.edits(rtx,edits);
        for (VideoOption option : values()) {
            if (!option.locked() && enabled.contains(option) != option.setting.savedValue())
                edits.put(option.setting.entry, new JsonPrimitive(enabled.contains(option)));
        }
        if (cap != VideoSettings.FPS_LIMIT.get()) edits.put(VideoSettings.FPS_LIMIT.entry, new JsonPrimitive(cap));
        String normalizedMode = normalizeRtMode(rtMode);
        if (!rtModeLocked() && !normalizedMode.equals(normalizeRtMode(VideoSettings.RT_MODE.savedValue())))
            edits.put(VideoSettings.RT_MODE.entry, new JsonPrimitive(normalizedMode));
        int clampedScale = Math.clamp(rtScale, 50, 100);
        if (!rtScaleLocked() && clampedScale != VideoSettings.RT_RENDER_SCALE.savedValue())
            edits.put(VideoSettings.RT_RENDER_SCALE.entry, new JsonPrimitive(clampedScale));
        if (!edits.isEmpty()) VIDEO.registry().saveEdits(edits);
    }
}
