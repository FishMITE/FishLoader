package org.moddedmite.fishloader.builtin.highway.api.diagnostics;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** Command bridge scoped to the game class loader. */
public final class DataMapDiagnostics {
    @FunctionalInterface
    public interface Query { List<String> run(String action, String arguments) throws IOException; }

    private static final ClassValue<DataMapDiagnostics> GAMES = new ClassValue<>() {
        protected DataMapDiagnostics computeValue(Class<?> type) { return new DataMapDiagnostics(); }
    };
    private volatile Query query;

    private DataMapDiagnostics() {}
    public static DataMapDiagnostics of(Class<?> game) { return GAMES.get(game); }
    public synchronized void bind(Query handler) {
        if (query != null) throw new IllegalStateException("Diagnostics already bound");
        query = Objects.requireNonNull(handler);
    }
    public List<String> execute(String action, String arguments) throws IOException {
        if (query == null) throw new IllegalStateException("Data maps are not ready");
        return query.run(action, arguments);
    }
}
