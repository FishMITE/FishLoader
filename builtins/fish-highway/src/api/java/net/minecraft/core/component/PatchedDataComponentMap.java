package net.minecraft.core.component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Mutable overrides on a shared, immutable prototype. */
public final class PatchedDataComponentMap implements DataComponentMap {
    private final DataComponentMap prototype;
    private final Map<DataComponentType<?>, Optional<?>> changes = new HashMap<>();

    // Stack comparisons can run for every slot on each tick.
    private DataComponentPatch cachedPatch;

    public PatchedDataComponentMap(DataComponentMap prototype) {
        this.prototype = prototype instanceof DataComponentMap.Snapshot
                ? prototype : DataComponentMap.builder().addAll(prototype).build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(DataComponentType<T> type) {
        var change = changes.get(type);
        return change == null ? prototype.get(type) : (T) change.orElse(null);
    }

    @Override
    public Set<DataComponentType<?>> keySet() {
        if (changes.isEmpty()) return prototype.keySet();
        var keys = new HashSet<>(prototype.keySet());
        changes.forEach((type, value) -> {
            if (value.isPresent()) keys.add(type);
            else keys.remove(type);
        });
        return Set.copyOf(keys);
    }

    public <T> T set(DataComponentType<T> type, T value) {
        T previous = get(type);
        update(type, Optional.of(value));
        return previous;
    }

    public <T> T remove(DataComponentType<T> type) {
        T previous = get(type);
        update(type, Optional.empty());
        return previous;
    }

    private void update(DataComponentType<?> type, Optional<?> value) {
        cachedPatch = null;
        if (Objects.equals(prototype.get(type), value.orElse(null))) changes.remove(type);
        else changes.put(type, value);
    }

    public DataComponentPatch asPatch() {
        if (cachedPatch == null) cachedPatch = DataComponentPatch.snapshot(changes);
        return cachedPatch;
    }

    public void applyPatch(DataComponentPatch patch) {
        for (var entry : patch.entrySet()) update(entry.getKey(), entry.getValue());
    }

    public void restorePatch(DataComponentPatch patch) {
        Objects.requireNonNull(patch);
        cachedPatch = null;
        changes.clear();
        applyPatch(patch);
    }

    public PatchedDataComponentMap rebase(DataComponentMap defaults) {
        if (prototype == defaults) return this;
        var result = new PatchedDataComponentMap(defaults);
        result.applyPatch(asPatch());
        return result;
    }

    public PatchedDataComponentMap copy() {
        var copy = new PatchedDataComponentMap(prototype);
        copy.changes.putAll(changes);
        return copy;
    }
}
