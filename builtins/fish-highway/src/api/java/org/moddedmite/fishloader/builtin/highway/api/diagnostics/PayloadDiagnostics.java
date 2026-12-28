package org.moddedmite.fishloader.builtin.highway.api.diagnostics;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** Command bridge scoped to the game class loader. */
public final class PayloadDiagnostics {

    @FunctionalInterface
    public interface Query { List<String> run(String action, Object target) throws IOException; }

    private static final ClassValue<PayloadDiagnostics> GAMES = new ClassValue<>() {
        protected PayloadDiagnostics computeValue(Class<?> type) { return new PayloadDiagnostics(); }
    };
    private volatile Query query;

    private PayloadDiagnostics() {}
    public static PayloadDiagnostics of(Class<?> game) { return GAMES.get(game); }
    public synchronized void bind(Query handler) {
        if (query != null) throw new IllegalStateException("Diagnostics already bound");
        query = Objects.requireNonNull(handler);
    }
    public List<String> execute(String action, Object target) throws IOException {
        if (query == null) throw new IllegalStateException("Payloads are not ready");
        return query.run(action, target);
    }
}
