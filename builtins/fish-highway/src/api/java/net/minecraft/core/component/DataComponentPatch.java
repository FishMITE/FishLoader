package net.minecraft.core.component;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** An absent key inherits the prototype. An empty Optional explicitly removes it. */
public final class DataComponentPatch {
    public static final DataComponentPatch EMPTY = new DataComponentPatch(Map.of());
    private final Map<DataComponentType<?>, Optional<?>> changes;

    private DataComponentPatch(Map<DataComponentType<?>, Optional<?>> changes) {
        this.changes = Map.copyOf(changes);
    }

    static DataComponentPatch snapshot(Map<DataComponentType<?>, Optional<?>> changes) {
        return changes.isEmpty() ? EMPTY : new DataComponentPatch(changes);
    }

    /** Returns null if the component is unchanged. */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> get(DataComponentType<T> type) {
        return (Optional<T>) changes.get(type);
    }

    public Set<Map.Entry<DataComponentType<?>, Optional<?>>> entrySet() { return changes.entrySet(); }
    public Set<DataComponentType<?>> keySet() { return changes.keySet(); }
    public boolean isPatched(DataComponentType<?> type) { return changes.containsKey(type); }
    public int size() { return changes.size(); }
    public boolean isEmpty() { return changes.isEmpty(); }

    @Override
    public boolean equals(Object other) {
        return other instanceof DataComponentPatch patch && changes.equals(patch.changes);
    }

    @Override
    public int hashCode() { return changes.hashCode(); }

    public DataComponentPatch without(DataComponentType<?> type) {
        if (!changes.containsKey(type)) return this;
        var copy = new HashMap<>(changes);
        copy.remove(type);
        return snapshot(copy);
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final Map<DataComponentType<?>, Optional<?>> changes = new HashMap<>();

        public <T> Builder set(DataComponentType<T> type, T value) {
            changes.put(Objects.requireNonNull(type), Optional.of(value));
            return this;
        }

        public <T> Builder set(TypedDataComponent<T> entry) {
            return set(entry.type(), entry.value());
        }

        public Builder set(Iterable<? extends TypedDataComponent<?>> entries) {
            for (var value : entries) set(value);
            return this;
        }

        public Builder addAll(DataComponentPatch patch) {
            changes.putAll(patch.changes);
            return this;
        }

        public Builder remove(DataComponentType<?> type) {
            changes.put(Objects.requireNonNull(type), Optional.empty());
            return this;
        }

        public DataComponentPatch build() { return snapshot(changes); }
    }
}
