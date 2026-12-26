package net.neoforged.neoforge.common.conditions;

import com.mojang.serialization.MapCodec;

import java.util.List;

public record AndCondition(List<ICondition> children) implements ICondition {
    public static final MapCodec<AndCondition> CODEC = ICondition.LIST_CODEC.fieldOf("values")
            .xmap(AndCondition::new, AndCondition::children);

    public AndCondition { children = List.copyOf(children); }

    @Override public boolean test(IContext context) {
        return children.stream().allMatch(condition -> condition.test(context));
    }

    @Override public MapCodec<AndCondition> codec() { return CODEC; }
}
