package org.lwjglx.graphics;

import java.io.InputStream;
import java.util.Objects;

/** Installed by a client extension before the first renderer is created. */
public final class LightingProgram {
    private LightingProgram() {}
    public enum Variant { BASE, GRID, DETAILED, WATER, WATER_POSITION, WATER_NATIVE, WATER_HDR, GBUFFER, COMPOSITE, BOUNCE, RELIGHT, TONEMAP, HDR10 }
    public record Compute(String probe, String shadow) {}

    public record TraceSettings(boolean photo,
            int depth,
            int limit,
            int captureSamples,
            int spp,
            int debug,
            boolean weather,
            boolean parallax,
            boolean motion,
            float aperture,
            float focus,
            boolean denoise,
            boolean waterRequested,
            boolean adaptive,
            boolean restir,
            boolean giReuse,
            boolean post,
            boolean diagnostics,
            int options) {}

    /** Renderer defaults when no extension supplies an override. */
    public enum Feature {
        ADAPTIVE_PROBES(false),
        AUTO_EXPOSURE(true),
        CAUSTICS(true),
        CONTACT_SHADOWS(true),
        DEEP_BOUNCE(false),
        DYNAMIC_STATS(false),
        EXPOSURE_RAMP(true),
        FAST_PROBES(false),
        FIXED_EXPOSURE(false),
        FOLIAGE(true),
        FOLIAGE_AA(true),
        HDR10(false),
        HIGHLIGHT_COMPRESSION(true),
        MATERIALS(true),
        MATERIAL_MAPS(true),
        METAL_LIBRARY(false),
        NEAR_AO(false),
        NEAR_PROBES(false),
        PROBES(true),
        REFLECTION_HISTORY(true),
        REFRACTION(true),
        RESERVOIRS(false),
        ROUGH_REFLECTIONS(false),
        RTX_FIXED_EXPOSURE(false),
        SECOND_BOUNCE(true),
        SKY_TRANSPORT(false),
        SPATIAL_LIGHTS(true),
        SPLIT_DENOISE(false),
        SUBCELL_PROBES(false),
        SUN_SHAFTS(true),
        TAA(false),
        TEMPORAL_UPSCALE(false),
        THIRD_BOUNCE(false),
        WATER_OPTICS(true),
        WIND(true);

        public final boolean defaultEnabled;
        Feature(boolean defaultEnabled) { this.defaultEnabled = defaultEnabled; }
    }

    /** Performance switches are independent of the selected lighting mode. */
    public interface Performance {
        default boolean profiling() { return false; }
        default boolean minimalProfile() { return false; }
        default boolean terrainBatch() { return false; }
        default boolean terrainBudget() { return false; }
    }

    private static final Performance DEFAULT_PERFORMANCE = new Performance() {};

    public static Performance performance() {
        return installed() ? provider : DEFAULT_PERFORMANCE;
    }

    public interface Provider extends Performance {
        default boolean enabled(Feature feature) { return feature.defaultEnabled; }
        default float renderScale() { return 1; }
        TraceSettings settings(boolean materialMaps, boolean materials);
        int sceneOptions(int flags, boolean water, boolean emitters, float rain);
        org.lwjglx.vulkan.PostPass newPostPass();
        org.lwjglx.vulkan.DynamicGeometry newGeometry();
        org.lwjglx.vulkan.RayPipeline.Reconstruction newReconstruction();
        org.lwjglx.vulkan.RayPipeline.Sun newSun(org.lwjglx.vulkan.VulkanContext context);
        org.lwjglx.vulkan.RayPipeline newPipeline(org.lwjglx.vulkan.VulkanContext context);
        RayScene newScene();
        RayScene.Budget newBudget();
        String mode();
        String fragment(Variant variant, boolean cinematic, boolean quality, boolean metal, boolean temporal, boolean scaled);
        Compute compute(boolean cinematic, boolean quality, boolean gi, boolean subcell,
                        boolean nearAO, boolean nearProbes, boolean split);
    }

    private static volatile Provider provider;

    public static boolean enabled(Feature feature) {
        return installed() ? provider.enabled(feature) : feature.defaultEnabled;
    }
    public static float renderScale() { return installed() ? provider.renderScale() : 1; }

    public static boolean installed() { return provider != null; }
    public static Provider provider() { return Objects.requireNonNull(provider, "No lighting provider"); }
    public static void register(Provider value) { provider = Objects.requireNonNull(value); }
    public static String mode() { return installed() ? provider.mode() : "off"; }

    public static InputStream open(String name) {
        return "off".equals(mode()) ? null : provider.getClass().getResourceAsStream("/org/lwjglx/vulkan/" + name);
    }
}
