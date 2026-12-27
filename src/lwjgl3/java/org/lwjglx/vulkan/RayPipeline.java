package org.lwjglx.vulkan;

import org.lwjglx.graphics.RayScene;

/** A tracing pass belongs to one swapchain. Reconstruction belongs to the logical device. */
public interface RayPipeline extends AutoCloseable {
    void create(long textureLayout, long stateLayout, TerrainTargets targets);
    void prepareWater(boolean available);
    boolean water();
    boolean reused();
    PostPass post();
    boolean trace(Frame frame, int index, RayScene scene, DynamicGeometry geometry, TerrainLightingData data,
                  long atlas, long grid, TerrainTargets targets, float alpha, boolean capture);
    void invalidate();
    @Override void close();

    interface Sun extends AutoCloseable {
        void create(long textureLayout, long stateLayout, TerrainTargets targets, int width, int height) throws Throwable;
        long trace(Frame frame, int index, boolean acquired, TerrainLightingData data, int sequence, boolean reflect);
        long layout();
        long pipeline();
        NativeWater water();
        @Override void close();
    }

    interface Reconstruction {
        Reconstruction NONE = new Reconstruction() {};
        default void load() {}
        default void device(VulkanContext vk, boolean storage) {}
        default void marker(int phase) {}
        default boolean frames() { return false; }
        default String generation() { return "FG off"; }
        default void hudless(Frame frame, long source, int w, int h, int format) {}
        default void shutdown() {}
    }
}
