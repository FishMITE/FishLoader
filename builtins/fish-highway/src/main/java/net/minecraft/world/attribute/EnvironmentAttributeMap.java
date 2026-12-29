package net.minecraft.world.attribute;

import com.mojang.serialization.Codec;
import java.util.*;

public final class EnvironmentAttributeMap {
    public static final EnvironmentAttributeMap EMPTY = new EnvironmentAttributeMap(Map.of());
    @SuppressWarnings("unchecked")
    public static final Codec<EnvironmentAttributeMap> CODEC = Codec.lazyInitialized(
            () -> Codec.dispatchedMap(EnvironmentAttributes.CODEC, EnvironmentAttribute::valueCodec)
                    .xmap(map -> new EnvironmentAttributeMap((Map<EnvironmentAttribute<?>, Object>) (Map<?, ?>) map),
                            m -> (Map) m.values));
    final Map<EnvironmentAttribute<?>, Object> values;

    private EnvironmentAttributeMap(Map<EnvironmentAttribute<?>, Object> values) {
        this.values = values.isEmpty() ? Map.of() : Map.copyOf(values);
    }

    public static Builder builder() { return new Builder(); }

    @SuppressWarnings("unchecked")
    public <T> T get(EnvironmentAttribute<T> attribute) {
        return (T) values.get(attribute);
    }

    public boolean contains(EnvironmentAttribute<?> attribute) {
        return values.containsKey(attribute);
    }

    public Set<EnvironmentAttribute<?>> keySet() {
        return values.keySet();
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public <T> T applyModifier(EnvironmentAttribute<T> attribute, T baseValue) {
        T value = get(attribute);
        return value != null ? value : baseValue;
    }

    @Override public boolean equals(Object obj) {
        return obj == this || (obj instanceof EnvironmentAttributeMap other && values.equals(other.values));
    }

    @Override public int hashCode() { return values.hashCode(); }
    @Override public String toString() { return values.toString(); }

    public static final class Builder {
        private final Map<EnvironmentAttribute<?>, Object> values = new HashMap<>();
        public <T> Builder set(EnvironmentAttribute<T> key, T value) { values.put(key, value); return this; }
        public Builder putAll(EnvironmentAttributeMap map) { values.putAll(map.values); return this; }
        public EnvironmentAttributeMap build() { return values.isEmpty() ? EMPTY : new EnvironmentAttributeMap(values); }
    }
}
