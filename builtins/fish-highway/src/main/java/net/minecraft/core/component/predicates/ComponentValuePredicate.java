package net.minecraft.core.component.predicates;

import com.mojang.serialization.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.component.*;

/** Binds a serializable condition to a component, resolving the component only at match time. */
public record ComponentValuePredicate<P>(Type<P> type, Optional<P> condition) implements DataComponentPredicate {
    public ComponentValuePredicate {
        Objects.requireNonNull(type);
        Objects.requireNonNull(condition);
    }

    @Override public boolean matches(DataComponentGetter values) {
        return type.test.test(values, condition);
    }

    @Override public boolean covers(DataComponentType<?> component) {
        return type.component.get() == component;
    }

    public static final class Type<P> implements DataComponentPredicate.Type<ComponentValuePredicate<P>> {
        private final Supplier<? extends DataComponentType<?>> component;
        private final BiPredicate<DataComponentGetter, Optional<P>> test;
        private final Codec<ComponentValuePredicate<P>> codec;

        public <V> Type(Supplier<DataComponentType<V>> component, String field, Codec<P> condition,
                        BiPredicate<P, V> matches) {
            this.component = Objects.requireNonNull(component);
            Objects.requireNonNull(matches);
            test = (values, constraint) -> {
                V value = values.get(component.get());
                return value != null && (constraint.isEmpty() || matches.test(constraint.get(), value));
            };
            codec = PredicateCodecs.fields(condition.optionalFieldOf(field))
                    .xmap(p -> new ComponentValuePredicate<>(this, p), ComponentValuePredicate::condition)
                    .validate(p -> p.type == this ? DataResult.success(p)
                            : DataResult.error(() -> "Condition belongs to a different component"));
        }

        public ComponentValuePredicate<P> matching(P condition) {
            return new ComponentValuePredicate<>(this, Optional.of(condition));
        }

        @Override public boolean accepts(DataComponentPredicate predicate) {
            return predicate instanceof ComponentValuePredicate<?> value && value.type == this;
        }

        @Override public Codec<ComponentValuePredicate<P>> codec() { return codec; }
    }
}
