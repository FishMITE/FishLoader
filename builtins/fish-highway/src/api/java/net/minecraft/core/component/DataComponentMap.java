package net.minecraft.core.component;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public interface DataComponentMap extends Iterable<TypedDataComponent<?>> {
    DataComponentMap EMPTY = new Snapshot(Map.of());

    <T> T get(DataComponentType<T> type);
    Set<DataComponentType<?>> keySet();

    default boolean has(DataComponentType<?> type) { return get(type) != null; }
    default int size() { return keySet().size(); }
    default boolean isEmpty() { return keySet().isEmpty(); }

    default <T> T getOrDefault(DataComponentType<T> type, T fallback) {
        T value = get(type);
        return value == null ? fallback : value;
    }

    default <T> TypedDataComponent<T> getTyped(DataComponentType<T> type) {
        T value = get(type);
        return value == null ? null : new TypedDataComponent<>(type, value);
    }

    @Override
    default Iterator<TypedDataComponent<?>> iterator() {
        return keySet().stream().<TypedDataComponent<?>>map(this::getTyped).iterator();
    }

    static Builder builder() { return new Builder(); }

    final class Builder {
        private final Map<DataComponentType<?>, Object> values = new HashMap<>();

        public <T> Builder set(DataComponentType<T> type, T value) {
            values.put(Objects.requireNonNull(type), Objects.requireNonNull(value));
            return this;
        }

        @SuppressWarnings("unchecked")
        public <T> T get(DataComponentType<T> type) { return (T) values.get(type); }
        public Builder remove(DataComponentType<?> type) {
            values.remove(type);
            return this;
        }

        public Builder addAll(DataComponentMap source) {
            for (var entry : source) values.put(entry.type(), entry.value());
            return this;
        }

        public DataComponentMap build() {
            return values.isEmpty() ? EMPTY : new Snapshot(Map.copyOf(values));
        }
    }

    final class Snapshot implements DataComponentMap {
        private final Map<DataComponentType<?>, Object> values;

        private Snapshot(Map<DataComponentType<?>, Object> values) { this.values = values; }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T get(DataComponentType<T> type) { return (T) values.get(type); }

        @Override
        public Set<DataComponentType<?>> keySet() { return values.keySet(); }

        @Override
        public boolean equals(Object other) { return other instanceof Snapshot map && values.equals(map.values); }

        @Override
        public int hashCode() { return values.hashCode(); }
    }
}
