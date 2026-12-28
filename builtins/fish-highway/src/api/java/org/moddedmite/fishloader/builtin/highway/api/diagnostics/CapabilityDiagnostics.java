package org.moddedmite.fishloader.builtin.highway.api.diagnostics;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** Command bridge scoped to the game class loader. */
public final class CapabilityDiagnostics {
    public record Position(Object world, int x, int y, int z) {}

    @FunctionalInterface
    public interface Query { List<String> run(String action, Object target) throws IOException; }

    private static final ClassValue<CapabilityDiagnostics> GAMES = new ClassValue<>() {
        protected CapabilityDiagnostics computeValue(Class<?> type) { return new CapabilityDiagnostics(); }
    };
    private volatile Query query;

    private CapabilityDiagnostics() {}
    public static CapabilityDiagnostics of(Class<?> game) { return GAMES.get(game); }
    public synchronized void bind(Query handler) {
        if (query != null) throw new IllegalStateException("Diagnostics already bound");
        query = Objects.requireNonNull(handler);
    }
    public List<String> execute(String action, Object target) throws IOException {
        if (query == null) throw new IllegalStateException("Capabilities are not ready");
        return query.run(action, target);
    }
}
