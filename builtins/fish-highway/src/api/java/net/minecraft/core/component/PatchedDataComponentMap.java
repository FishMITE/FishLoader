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
    private java.util.function.Consumer<DataComponentMap> committed;

    public void onCommit(java.util.function.Consumer<DataComponentMap> listener) {
        committed = listener;
    }

    private void publish() {
        if (committed != null) committed.accept(this);
    }
    private final Map<DataComponentType<?>, Optional<?>> changes = new HashMap<>();

    // Stack comparisons can run for every slot on each tick.
    private DataComponentPatch cachedPatch;

    private final java.util.function.Consumer<DataComponentMap> validator;

    public PatchedDataComponentMap(DataComponentMap prototype) {
        this(prototype, null);
    }

    public PatchedDataComponentMap(DataComponentMap prototype, java.util.function.Consumer<DataComponentMap> validator) {
        this.validator = validator;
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
        publish();
        return previous;
    }

    public <T> T remove(DataComponentType<T> type) {
        T previous = get(type);
        update(type, Optional.empty());
        publish();
        return previous;
    }

    private void update(DataComponentType<?> type, Optional<?> value) {
        var previous = changes.get(type);
        put(type, value);
        if (validator != null) {
            try { validator.accept(this); }
            catch (RuntimeException failure) {
                if (previous == null) changes.remove(type);
                else changes.put(type, previous);
                cachedPatch = null;
                throw failure;
            }
        }
    }

    private void put(DataComponentType<?> type, Optional<?> value) {
        cachedPatch = null;
        if (Objects.equals(prototype.get(type), value.orElse(null))) changes.remove(type);
        else changes.put(type, value);
    }

    public DataComponentMap prototype() { return prototype; }

    public DataComponentPatch asPatch() {
        if (cachedPatch == null) cachedPatch = DataComponentPatch.snapshot(changes);
        return cachedPatch;
    }

    public void applyPatch(DataComponentPatch patch) {
        replace(patch, false);
        publish();
    }

    public void restorePatch(DataComponentPatch patch) {
        Objects.requireNonNull(patch);
        replace(patch, true);
        publish();
    }

    private void replace(DataComponentPatch patch, boolean reset) {
        var target = validator == null ? this : copy();
        if (reset) {
            target.changes.clear();
            target.cachedPatch = null;
        }
        for (var entry : patch.entrySet()) target.put(entry.getKey(), entry.getValue());
        if (validator != null) {
            validator.accept(target);
            changes.clear();
            changes.putAll(target.changes);
            cachedPatch = null;
        }
    }

    public PatchedDataComponentMap rebase(DataComponentMap defaults) {
        if (prototype == defaults) return this;
        var result = new PatchedDataComponentMap(defaults, validator);
        result.applyPatch(asPatch());
        return result;
    }

    public PatchedDataComponentMap copy() {
        var copy = new PatchedDataComponentMap(prototype, validator);
        copy.changes.putAll(changes);
        return copy;
    }
}
