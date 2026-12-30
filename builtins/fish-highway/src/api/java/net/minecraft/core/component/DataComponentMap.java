package net.minecraft.core.component;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public interface DataComponentMap extends DataComponentGetter, Iterable<TypedDataComponent<?>> {
    DataComponentMap EMPTY = new Snapshot(Map.of());

    Set<DataComponentType<?>> keySet();

    default int size() { return keySet().size(); }
    default boolean isEmpty() { return keySet().isEmpty(); }

    @Override
    default Iterator<TypedDataComponent<?>> iterator() {
        return keySet().stream().<TypedDataComponent<?>>map(this::getTyped).iterator();
    }

    static Builder builder() { return new Builder(); }

    final class Builder implements net.neoforged.neoforge.common.extensions.IDataComponentMapBuilderExtensions {
        private final Map<DataComponentType<?>, Object> values = new HashMap<>();

        private java.util.function.Consumer<DataComponentType<?>> observer;

        /** Observe subsequent declarations, including removals of absent keys. */
        public Builder onWrite(java.util.function.Consumer<DataComponentType<?>> observer) {
            this.observer = Objects.requireNonNull(observer);
            return this;
        }

        public <T> Builder set(DataComponentType<T> type, T value) {
            Objects.requireNonNull(type);
            if (value == null) return remove(type);
            values.put(type, value);
            if (observer != null) observer.accept(type);
            return this;
        }

        @SuppressWarnings("unchecked")
        public <T> T get(DataComponentType<? extends T> type) { return (T) values.get(type); }
        public Builder remove(DataComponentType<?> type) {
            values.remove(type);
            if (observer != null) observer.accept(type);
            return this;
        }

        public <T> Builder set(TypedDataComponent<T> value) {
            return set(value.type(), value.value());
        }

        public Builder addAll(DataComponentMap source) {
            for (var entry : source) set(entry);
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
        public <T> T get(DataComponentType<? extends T> type) { return (T) values.get(type); }

        @Override
        public Set<DataComponentType<?>> keySet() { return values.keySet(); }

        @Override
        public boolean equals(Object other) { return other instanceof Snapshot map && values.equals(map.values); }

        @Override
        public int hashCode() { return values.hashCode(); }
    }
}
