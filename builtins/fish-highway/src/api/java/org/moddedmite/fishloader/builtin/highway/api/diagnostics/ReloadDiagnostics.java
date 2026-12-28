package org.moddedmite.fishloader.builtin.highway.api.diagnostics;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** Command bridge scoped to the game class loader. */
public final class ReloadDiagnostics {

    @FunctionalInterface
    public interface Query { List<String> run(String action, String target) throws IOException; }

    private static final ClassValue<ReloadDiagnostics> GAMES = new ClassValue<>() {
        protected ReloadDiagnostics computeValue(Class<?> type) { return new ReloadDiagnostics(); }
    };
    private volatile Query query;

    private ReloadDiagnostics() {}
    public static ReloadDiagnostics of(Class<?> game) { return GAMES.get(game); }
    public synchronized void bind(Query handler) {
        if (query != null) throw new IllegalStateException("Diagnostics already bound");
        query = Objects.requireNonNull(handler);
    }
    public List<String> execute(String action, String target) throws IOException {
        if (query == null) throw new IllegalStateException("Server resources are not ready");
        return query.run(action, target);
    }
}
