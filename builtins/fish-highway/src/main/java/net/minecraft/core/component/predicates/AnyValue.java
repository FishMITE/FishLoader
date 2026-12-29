package net.minecraft.core.component.predicates;

import com.mojang.serialization.*;
import net.minecraft.core.component.*;

public record AnyValue(DataComponentType<?> type) implements DataComponentPredicate {
    @Override public boolean matches(DataComponentGetter components) { return components.has(type); }

    public record Type(DataComponentType<?> component) implements DataComponentPredicate.Type<AnyValue> {
        @Override public Codec<AnyValue> codec() {
            return Codec.unboundedMap(Codec.STRING, Codec.PASSTHROUGH).validate(values -> values.isEmpty()
                    ? DataResult.success(values) : DataResult.error(() -> "Presence check requires {}"))
                    .xmap(values -> new AnyValue(component), value -> java.util.Map.of());
        }
    }
}
