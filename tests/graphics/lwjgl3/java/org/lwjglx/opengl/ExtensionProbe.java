package org.lwjglx.opengl;

import java.lang.reflect.Proxy;
import org.lwjglx.graphics.Renderer;
import org.lwjglx.graphics.RenderExtension;

public final class ExtensionProbe {
    public static void verify() {
        var trace = new StringBuilder();
        var renderer = (Renderer) Proxy.newProxyInstance(Renderer.class.getClassLoader(),
                new Class<?>[]{Renderer.class}, (proxy, method, args) -> {
                    trace.append(method.getName());
                    return true;
                });
        var session = new RenderExtensions();
        session.register(() -> new RenderExtension() {
            @Override public void prepare(Renderer renderer) { trace.append('A'); }
            @Override public void ready(long window) { trace.append('R'); }
            @Override public void resize(int w, int h) { trace.append('S'); }
            @Override public void beforePresent() { trace.append('<'); }
            @Override public void afterPresent(boolean ok) { trace.append(ok ? '>' : '!'); }
            @Override public void releaseChunks() { trace.append('C'); }
            @Override public void close() { trace.append('a'); }
        });
        session.register(() -> new RenderExtension() {
            @Override public void prepare(Renderer renderer) {
                trace.append('B');
                if (trace.length() == 2) throw new UnsupportedOperationException();
            }
            @Override public void close() { trace.append('b'); }
        });
        try {
            session.prepare(renderer);
            throw new AssertionError("Expected initialization failure");
        } catch (UnsupportedOperationException expected) {
            session.close();
        }
        session.prepare(renderer);
        session.ready(1);
        session.resize(640, 480);
        session.present(renderer);
        session.releaseChunks();
        session.close();
        session.close();
        if (!"ABbaABRS<present>Cba".contentEquals(trace)) throw new AssertionError(trace);
    }
}
