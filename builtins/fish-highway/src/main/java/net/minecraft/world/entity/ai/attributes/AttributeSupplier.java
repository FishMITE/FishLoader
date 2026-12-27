package net.minecraft.world.entity.ai.attributes;

import net.minecraft.*;
import net.minecraft.core.Holder;
import java.util.*;

public record AttributeSupplier(Map<Attribute, Double> values) {
    public AttributeSupplier { values = Map.copyOf(values); }
    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        private final Map<Attribute, Double> values = new LinkedHashMap<>();
        public Builder add(Holder<Attribute> key) { return add(key, key.value().getDefaultValue()); }
        public Builder add(Holder<Attribute> key, double value) {
            if (values.putIfAbsent(key.value(), value) != null) throw new IllegalArgumentException("Duplicate " + key);
            return this;
        }
        public AttributeSupplier build() { return new AttributeSupplier(values); }
    }
}
