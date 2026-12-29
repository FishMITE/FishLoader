package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record InvertedLootItemCondition(LootItemCondition term) implements LootItemCondition {
    public static final MapCodec<InvertedLootItemCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            LootItemCondition.DIRECT_CODEC.fieldOf("term").forGetter(InvertedLootItemCondition::term)
    ).apply(i, InvertedLootItemCondition::new));

    public static LootItemCondition.Builder invert(LootItemCondition.Builder term) {
        return () -> new InvertedLootItemCondition(term.build());
    }

    @Override public boolean test(LootContext context) { return !term.test(context); }
    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return term.getReferencedContextParams(); }
    @Override public void validate(ValidationContext context) {
        LootItemCondition.super.validate(context);
        term.validate(context.forChild(".term"));
    }
    @Override public LootItemConditionType getType() { return LootRegistries.INVERTED; }
}
