package org.lwjglx.opengl;

import java.util.ArrayList;
import java.util.Objects;
import java.util.function.Supplier;
import org.lwjglx.graphics.Renderer;
import org.lwjglx.graphics.RenderExtension;

final class RenderExtensions implements AutoCloseable {
    private final ArrayList<Supplier<? extends RenderExtension>> factories = new ArrayList<>();
    private final ArrayList<RenderExtension> active = new ArrayList<>();
    private boolean started;

    void register(Supplier<? extends RenderExtension> factory) {
        if (started) throw new IllegalStateException("Renderer already active");
        factories.add(Objects.requireNonNull(factory));
    }

    void prepare(Renderer renderer) {
        started = true;
        for (var factory : factories) {
            var extension = Objects.requireNonNull(factory.get());
            active.add(extension);
            extension.prepare(renderer);
        }
    }

    void ready(long window) {
        for (var extension : active) extension.ready(window);
    }

    void resize(int width, int height) {
        for (var extension : active) extension.resize(width, height);
    }

    void releaseChunks() {
        for (var extension : active) extension.releaseChunks();
    }

    boolean present(Renderer renderer) {
        for (var extension : active) extension.beforePresent();
        boolean presented = renderer.present();
        for (var extension : active) extension.afterPresent(presented);
        return presented;
    }

    @Override public void close() {
        while (!active.isEmpty()) {
            try {
                active.removeLast().close();
            } catch (RuntimeException | LinkageError failure) {
                System.err.println("Render extension cleanup failed: " + failure);
            }
        }
        started = false;
    }
}
