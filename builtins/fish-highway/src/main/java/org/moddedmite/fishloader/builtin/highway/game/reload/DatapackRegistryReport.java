package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import java.util.*;

/** Keep only winning file metadata. World definitions retain their opening source until the save closes. */
record DatapackRegistryReport(Map<String, Table> tables) {
    static final DatapackRegistryReport EMPTY = new DatapackRegistryReport(Map.of());
    record Source(String origin, String sha256, String decision) {
        boolean matches(Source other) {
            return other != null && origin.equals(other.origin) && sha256.equals(other.sha256);
        }
    }
    record Table(String registry, String owner, String lifecycle, boolean synced, int size,
                 Map<String, Source> effective, Map<String, Source> selected, Set<String> pending) {
        String summary() {
            return registry + " owner=" + owner + " lifecycle=" + lifecycle + " entries=" + size
                    + " synced=" + synced + " restart=" + pending.size();
        }
    }

    int pendingCount() { return tables.values().stream().mapToInt(t -> t.pending.size()).sum(); }

    void explain(String directory, String id, List<String> lines) {
        var table = tables.get(directory);
        if (table == null || !table.effective.containsKey(id) && !table.selected.containsKey(id)) return;
        lines.add(table.summary());
        var current = table.effective.get(id);
        lines.add("effective=" + (current == null ? "absent" : current.origin + " " + current.decision + " " + current.sha256));
        if (table.pending.contains(id)) {
            var next = table.selected.get(id);
            lines.add("pending_reopen=" + (next == null ? "removed" : next.origin + " " + next.sha256));
        }
    }

    static Table describe(String key, String owner, boolean reloadable, boolean synced, int size,
                          String directory, HighwayResourceManager resources, Table previous) {
        var winners = new TreeMap<String, HighwayResourceManager.FileResource>();
        for (var file : resources.list(directory)) winners.put(file.id(directory).toString(), file);
        var selected = new TreeMap<String, Source>();
        winners.forEach((id, file) -> selected.put(id, new Source(file.origin(), file.digest(), file.decision())));
        var effective = reloadable || previous == null ? Collections.unmodifiableMap(selected) : previous.effective;
        var pending = new TreeSet<>(effective.keySet());
        pending.addAll(selected.keySet());
        pending.removeIf(id -> effective.containsKey(id) && effective.get(id).matches(selected.get(id)));
        return new Table(key, owner, reloadable ? "reloadable" : "world", synced, size, effective,
                Collections.unmodifiableMap(selected), Collections.unmodifiableSet(pending));
    }
}
