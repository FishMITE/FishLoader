package org.moddedmite.fishloader.builtin.highway.api;

import net.minecraft.resources.Identifier;

import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Per-game-loader handoff. EntityList and TileEntity may initialize before the game registries. */
public final class LegacyTypes {
    public record Entry(Class<?> implementation, Identifier key, String alias, int id) {}

    private static final ClassValue<LegacyTypes> TABLES = new ClassValue<>() {
        @Override protected LegacyTypes computeValue(Class<?> type) { return new LegacyTypes(type); }
    };

    public static LegacyTypes of(Class<?> base) { return TABLES.get(base); }

    private final BitSet occupied = new BitSet();
    private final Class<?> base;
    private final Map<Class<?>, Entry> entries = new LinkedHashMap<>();
    private final Map<Identifier, Class<?>> keys = new HashMap<>();
    private final Map<Class<?>, Identifier> modern = new HashMap<>();
    private Consumer<Entry> importer;
    private boolean closed;

    private LegacyTypes(Class<?> base) { this.base = base; }

    public boolean occupied(int id) { return id >= 0 && occupied.get(id); }

    public void checkOpen() {
        if (closed) throw new IllegalStateException("Legacy type registration is closed for " + base.getName());
    }

    public void register(Class<?> implementation, Identifier key, String alias, int id) {
        if (closed) throw new IllegalStateException("Legacy type registration is closed");
        if (occupied(id) || !base.isAssignableFrom(implementation) || entries.containsKey(implementation)
                || modern.containsKey(implementation) || keys.containsKey(key)) {
            throw new IllegalArgumentException("Conflicting legacy mapping " + key + " for " + implementation);
        }
        var entry = new Entry(implementation, key, alias, id);
        if (importer != null) importer.accept(entry);
        if (id >= 0) occupied.set(id);
        entries.put(implementation, entry);
        keys.put(key, implementation);
    }

    public void attach(Consumer<Entry> importer) {
        if (closed || this.importer != null) throw new IllegalStateException("Already attached " + base);
        this.importer = importer;
        entries.values().forEach(importer);
    }

    public void recordModern(Class<?> implementation, Identifier key) {
        if (closed) throw new IllegalStateException("Legacy type registration is closed");
        modern.put(implementation, key);
    }

    public Identifier modernKey(Class<?> implementation) { return modern.get(implementation); }

    public void close() { closed = true; }
}
