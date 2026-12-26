package net.neoforged.neoforge.common.conditions;

import com.mojang.serialization.MapCodec;

import java.util.Objects;

public record NotCondition(ICondition value) implements ICondition {
    public static final MapCodec<NotCondition> CODEC = ICondition.CODEC.fieldOf("value")
            .xmap(NotCondition::new, NotCondition::value);

    public NotCondition { Objects.requireNonNull(value); }

    @Override public boolean test(IContext context) { return !value.test(context); }
    @Override public MapCodec<NotCondition> codec() { return CODEC; }
}
