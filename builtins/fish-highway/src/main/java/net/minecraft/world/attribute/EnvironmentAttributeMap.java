package net.minecraft.world.attribute;

import java.util.*;

public final class EnvironmentAttributeMap {
    public static final EnvironmentAttributeMap EMPTY = new EnvironmentAttributeMap(Map.of());
    final Map<EnvironmentAttribute<?>, Object> values;

    private EnvironmentAttributeMap(Map<EnvironmentAttribute<?>, Object> values) { this.values = Map.copyOf(values); }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final Map<EnvironmentAttribute<?>, Object> values = new HashMap<>();
        public <T> Builder set(EnvironmentAttribute<T> key, T value) { values.put(key, value); return this; }
        public Builder putAll(EnvironmentAttributeMap map) { values.putAll(map.values); return this; }
        public EnvironmentAttributeMap build() { return new EnvironmentAttributeMap(values); }
    }
}
