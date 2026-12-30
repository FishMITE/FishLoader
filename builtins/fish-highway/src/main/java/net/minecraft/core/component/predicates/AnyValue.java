package net.minecraft.core.component.predicates;

import com.mojang.serialization.*;
import net.minecraft.core.component.*;

public record AnyValue(DataComponentType<?> type) implements DataComponentPredicate {
    @Override public boolean matches(DataComponentGetter components) { return components.has(type); }

    public record Type(DataComponentType<?> component) implements DataComponentPredicate.Type<AnyValue> {
        @Override public boolean accepts(DataComponentPredicate predicate) {
            return predicate instanceof AnyValue any && any.type == component;
        }

        @Override public Codec<AnyValue> codec() {
            return Codec.unboundedMap(Codec.STRING, Codec.PASSTHROUGH).validate(values -> values.isEmpty()
                    ? DataResult.success(values) : DataResult.error(() -> "Presence check requires {}"))
                    .xmap(values -> new AnyValue(component), value -> java.util.Map.of())
                    .validate(v -> v.type == component ? DataResult.success(v)
                            : DataResult.error(() -> "Presence check belongs to a different component"));
        }
    }

    @Override public boolean covers(DataComponentType<?> component) {
        return component == type;
    }
}
