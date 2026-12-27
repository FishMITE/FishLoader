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

    public interface Provider {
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

    public static boolean installed() { return provider != null; }
    public static Provider provider() { return Objects.requireNonNull(provider, "No lighting provider"); }
    public static void register(Provider value) { provider = Objects.requireNonNull(value); }
    public static String mode() { return installed() ? provider.mode() : "off"; }

    public static InputStream open(String name) {
        return "off".equals(mode()) ? null : provider.getClass().getResourceAsStream("/org/lwjglx/vulkan/" + name);
    }
}
