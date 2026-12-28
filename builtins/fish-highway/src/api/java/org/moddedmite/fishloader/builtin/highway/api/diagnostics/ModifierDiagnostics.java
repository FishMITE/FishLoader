package org.moddedmite.fishloader.builtin.highway.api.diagnostics;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** Command bridge scoped to the game class loader. */
public final class ModifierDiagnostics {

    @FunctionalInterface
    public interface Query { List<String> run(String action, String target) throws IOException; }

    private static final ClassValue<ModifierDiagnostics> GAMES = new ClassValue<>() {
        protected ModifierDiagnostics computeValue(Class<?> type) { return new ModifierDiagnostics(); }
    };
    private volatile Query query;

    private ModifierDiagnostics() {}
    public static ModifierDiagnostics of(Class<?> game) { return GAMES.get(game); }
    public synchronized void bind(Query handler) {
        if (query != null) throw new IllegalStateException("Diagnostics already bound");
        query = Objects.requireNonNull(handler);
    }
    public List<String> execute(String action, String target) throws IOException {
        if (query == null) throw new IllegalStateException("Modifiers are not ready");
        return query.run(action, target);
    }
}
