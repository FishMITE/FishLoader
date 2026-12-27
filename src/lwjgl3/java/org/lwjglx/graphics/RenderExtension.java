package org.lwjglx.graphics;

/**
 * Register on the render thread before Display.create. Each renderer attempt
 * (including AUTO fallback) gets a fresh instance. Do not own the renderer.
 */
public interface RenderExtension extends AutoCloseable {
    /** Called before window preparation and device creation. */
    default void prepare(Renderer renderer) {}
    default void ready(long window) {}
    default void resize(int width, int height) {}
    default void beforePresent() {}
    default void afterPresent(boolean presented) {}
    default void releaseChunks() {}
    /** Called in reverse registration order, even after partial initialization. */
    @Override default void close() {}
}
