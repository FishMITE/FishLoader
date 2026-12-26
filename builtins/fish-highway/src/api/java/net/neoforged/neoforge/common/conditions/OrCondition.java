package net.neoforged.neoforge.common.conditions;

import com.mojang.serialization.MapCodec;

import java.util.List;

public record OrCondition(List<ICondition> values) implements ICondition {
    public static final MapCodec<OrCondition> CODEC = ICondition.LIST_CODEC.fieldOf("values")
            .xmap(OrCondition::new, OrCondition::values);

    public OrCondition { values = List.copyOf(values); }

    @Override public boolean test(IContext context) {
        return values.stream().anyMatch(condition -> condition.test(context));
    }

    @Override public MapCodec<OrCondition> codec() { return CODEC; }
}
