package org.moddedmite.fishloader.builtin.highway.api;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

import java.util.BitSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

/**
 * Internal bridge for the legacy builtins. The class token scopes each table to a Knot loader
 * without loading game classes in the parent or triggering Block/Item initialization on lookup.
 */
public final class LegacyBindings<T> {
    private static final ClassValue<LegacyBindings<?>> TABLES = new ClassValue<>() {
        @Override protected LegacyBindings<?> computeValue(Class<?> type) {
            return new LegacyBindings<>();
        }
    };

    @SuppressWarnings("unchecked")
    public static <T> LegacyBindings<T> of(Class<T> type) {
        return (LegacyBindings<T>) TABLES.get(type);
    }

    private record Allocation(Identifier name, int alternative) {}
    private record Mapping<T>(Identifier name, Supplier<T> value) {}
    private final Map<Integer, Mapping<T>> configured = new HashMap<>();
    private final Map<Integer, Allocation> allocations = new HashMap<>();
    private final BitSet reserved = new BitSet();
    private final IdentityHashMap<T, Identifier> pending = new IdentityHashMap<>();
    private Registry<T> registry;
    private IntPredicate claimed = slot -> false;
    private final BitSet original = new BitSet();
    private boolean eventsComplete;
    private volatile boolean closed;

    private LegacyBindings() {}

    public void markEventsComplete() {
        checkOpen();
        eventsComplete = true;
    }

    public boolean eventsComplete() {
        return eventsComplete;
    }

    public void close() {
        closed = true;
    }

    public void checkOpen() {
        if (closed) throw new IllegalStateException("Legacy registration is closed");
    }

    /** Reserve before modern allocation, but resolve only after all legacy event replays. */
    public void configure(int slot, Identifier name, Supplier<T> value) {
        checkOpen();
        if (configured.putIfAbsent(slot, new Mapping<>(name, value)) != null) {
            throw new IllegalArgumentException("Duplicate configured slot " + slot);
        }
        reserveSlot(slot);
    }

    public void applyConfigured() {
        checkOpen();
        configured.forEach((slot, mapping) -> {
            T value = mapping.value.get();
            var previous = registry.getKeyOrNull(value);
            if (previous != null && !previous.equals(mapping.name)) throw conflict(previous, mapping.name);
            bind(value, mapping.name);
            if (registry.getId(value) != slot) throw new IllegalStateException("Not the primary slot " + slot);
        });
        configured.clear();
    }

    /** Attach before touching game fields. Block initialization can re-enter the recipe events. */
    public void attach(Registry<T> registry) {
        attach(registry, slot -> false);
    }

    public void attach(Registry<T> registry, IntPredicate claimed) {
        checkOpen();
        if (this.registry != null) throw new IllegalStateException("Already attached " + registry.key());
        this.registry = registry;
        this.claimed = claimed;
        pending.forEach(this::bind);
        pending.clear();
    }

    // A snapshot after bootstrap would include mods registered inside Block.<clinit>.
    public void markOriginal(int slot) {
        checkOpen();
        original.set(slot);
    }

    public Identifier modKey(T value) {
        if (registry == null) return null;
        var key = registry.getKeyOrNull(value);
        return key == null || original.get(registry.getId(value)) ? null : key;
    }

    public boolean bound(int slot) {
        return registry != null && registry.get(slot).isPresent();
    }

    public synchronized boolean reserved(int slot) {
        return reserved.get(slot);
    }

    public Identifier configuredKey(int slot) {
        var mapping = configured.get(slot);
        return mapping == null ? null : mapping.name;
    }

    /** Includes slots reserved for ID-free factories before publication and intentionally empty item slots. */
    public boolean claimed(int slot) {
        return slot >= 0 && claimed.test(slot);
    }

    public boolean unavailable(int slot) {
        return claimed(slot) || bound(slot) || reserved(slot);
    }

    public synchronized void reserveSlot(int slot) {
        if (!closed && slot >= 0 && slot < 32000) reserved.set(slot);
    }

    /** Move a compatibility allocator reservation after ignoring its caller-selected numeric slot. */
    public synchronized void relocateReservation(int from, int to) {
        if (from == to) return;
        var allocation = allocations.remove(from);
        if (allocation != null) {
            var iterator = allocations.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                if (entry.getValue().equals(allocation)) {
                    reserved.clear(entry.getKey());
                    iterator.remove();
                }
            }
            if (allocation.name != null) allocations.put(to, allocation);
        }
        if (!configured.containsKey(from)) reserved.clear(from);
        reserveSlot(to);
    }

    /** The allocator's public return value and the slot after MITE's constructor offset may differ. */
    public synchronized void reserve(int slot, Identifier name, int alternative) {
        if (closed || slot < 0 || slot >= 32000) return;
        reserved.set(slot);
        var allocation = new Allocation(name, alternative);
        allocations.merge(slot, allocation, (first, second) ->
                first.equals(second) ? first : new Allocation(null, -1));
    }

    public synchronized Identifier resolve(String namespace, int slot, IntPredicate occupied) {
        var allocation = allocations.get(slot);
        if (allocation == null || allocation.name == null || namespace == null
                || !allocation.name.getNamespace().equalsIgnoreCase(namespace)) return null;
        // Never guess between two live objects, or between conflicting allocator names.
        if (allocation.alternative >= 0 && occupied.test(allocation.alternative)) return null;
        return allocation.name;
    }

    /** Resolve the old allocator's registered path without consulting an obsolete namespace argument. */
    public synchronized Identifier resolve(int slot, IntPredicate occupied) {
        var allocation = allocations.get(slot);
        if (allocation == null || allocation.name == null) return null;
        if (allocation.alternative >= 0 && occupied.test(allocation.alternative)) return null;
        return allocation.name;
    }

    /** Never re-key an original object. Replays of the same binding are harmless. */
    public void bind(T value, Identifier name) {
        checkOpen();
        if (registry == null) {
            var previous = pending.putIfAbsent(value, name);
            if (previous != null && !previous.equals(name)) throw conflict(previous, name);
            return;
        }
        var previous = registry.getKeyOrNull(value);
        if (previous == null) Registry.register(registry, name, value);
        else if (!original.get(registry.getId(value)) && !previous.equals(name)) throw conflict(previous, name);
    }

    private static IllegalArgumentException conflict(Identifier previous, Identifier name) {
        return new IllegalArgumentException("Conflicting legacy bindings " + previous + " and " + name);
    }
}
