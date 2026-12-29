package net.neoforged.neoforge.model.data;

import java.util.*;

/** Immutable render snapshot. Property values should also be immutable. */
public final class ModelData {
    public static final ModelData EMPTY = new ModelData(Map.of());
    private final Map<ModelProperty<?>, Object> values;

    private ModelData(Map<ModelProperty<?>, Object> values) {
        this.values = Collections.unmodifiableMap(new IdentityHashMap<>(values));
    }

    public Set<ModelProperty<?>> getProperties() { return values.keySet(); }
    public boolean has(ModelProperty<?> property) { return values.containsKey(property); }
    @SuppressWarnings("unchecked")
    public <T> T get(ModelProperty<T> property) { return (T)values.get(property); }
    public static Builder builder() { return EMPTY.derive(); }
    public Builder derive() { return new Builder(values); }
    public static <T> ModelData of(ModelProperty<T> property, T value) {
        return builder().with(property, value).build();
    }

    public static final class Builder {
        private final IdentityHashMap<ModelProperty<?>, Object> values;
        private Builder(Map<ModelProperty<?>, Object> base) { values = new IdentityHashMap<>(base); }
        public <T> Builder with(ModelProperty<T> property, T value) {
            if (!property.test(value)) throw new IllegalArgumentException("Invalid model property value " + value);
            values.put(property, value);
            return this;
        }
        public ModelData build() { return values.isEmpty() ? EMPTY : new ModelData(values); }
    }
}
