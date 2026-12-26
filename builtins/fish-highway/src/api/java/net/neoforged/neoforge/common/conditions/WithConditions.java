package net.neoforged.neoforge.common.conditions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public record WithConditions<T>(List<ICondition> conditions, T carrier) {
    public WithConditions {
        conditions = List.copyOf(conditions);
        Objects.requireNonNull(carrier);
    }

    public WithConditions(T carrier, ICondition... conditions) { this(List.of(conditions), carrier); }
    public WithConditions(T carrier) { this(List.of(), carrier); }

    public static <T> Builder<T> builder(T carrier) { return new Builder<T>().withCarrier(carrier); }

    public static class Builder<T> {
        private final List<ICondition> conditions = new ArrayList<>();
        private T carrier;

        public Builder<T> addCondition(ICondition... values) { return addCondition(List.of(values)); }
        public Builder<T> addCondition(Collection<ICondition> values) {
            conditions.addAll(values);
            return this;
        }

        public Builder<T> withCarrier(T value) {
            carrier = Objects.requireNonNull(value);
            return this;
        }

        public WithConditions<T> build() {
            if (conditions.isEmpty()) throw new IllegalStateException("Expected at least one condition");
            return new WithConditions<>(conditions, carrier);
        }
    }
}
