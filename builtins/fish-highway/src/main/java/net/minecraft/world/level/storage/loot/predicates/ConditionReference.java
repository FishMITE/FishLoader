package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;

public record ConditionReference(Identifier name) implements LootItemCondition {
    public static final MapCodec<ConditionReference> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("name").forGetter(ConditionReference::name)
    ).apply(i, ConditionReference::new));

    public static LootItemCondition.Builder conditionReference(Identifier name) {
        return () -> new ConditionReference(name);
    }

    @Override
    public boolean test(LootContext context) {
        var condition = context.lookupPredicate(name).orElse(null);
        if (condition == null) return false;
        if (!context.pushVisitedElement(LootContext.LootDataType.PREDICATE, condition)) return false;
        try {
            return condition.test(context);
        } finally {
            context.popVisitedElement(LootContext.LootDataType.PREDICATE, condition);
        }
    }

    @Override public LootItemConditionType getType() { return LootRegistries.REFERENCE_CONDITION; }
}
