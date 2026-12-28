package org.moddedmite.fishloader.builtin.highway.api.diagnostics;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** Command bridge scoped to the game class loader. */
public final class AttachmentDiagnostics {
    @FunctionalInterface
    public interface Query { List<String> run(String action, Object target) throws IOException; }

    private static final ClassValue<AttachmentDiagnostics> GAMES = new ClassValue<>() {
        protected AttachmentDiagnostics computeValue(Class<?> type) { return new AttachmentDiagnostics(); }
    };
    private volatile Query query;

    private AttachmentDiagnostics() {}
    public static AttachmentDiagnostics of(Class<?> game) { return GAMES.get(game); }
    public synchronized void bind(Query handler) {
        if (query != null) throw new IllegalStateException("Diagnostics already bound");
        query = Objects.requireNonNull(handler);
    }
    public List<String> execute(String action, Object target) throws IOException {
        if (query == null) throw new IllegalStateException("Attachments are not ready");
        return query.run(action, target);
    }
}
