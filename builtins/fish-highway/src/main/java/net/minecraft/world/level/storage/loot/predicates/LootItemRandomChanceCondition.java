package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.providers.number.*;

public record LootItemRandomChanceCondition(NumberProvider chance) implements LootItemCondition {
    public static final MapCodec<LootItemRandomChanceCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            NumberProviders.CODEC.fieldOf("chance").forGetter(LootItemRandomChanceCondition::chance)
    ).apply(i, LootItemRandomChanceCondition::new));

    public static LootItemCondition.Builder randomChance(float chance) {
        return () -> new LootItemRandomChanceCondition(ConstantValue.exactly(chance));
    }

    public static LootItemCondition.Builder randomChance(NumberProvider chance) {
        return () -> new LootItemRandomChanceCondition(chance);
    }

    @Override
    public boolean test(LootContext context) {
        float p = chance.getFloat(context);
        return context.getRandom().nextFloat() < p;
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return chance.getReferencedContextParams(); }
    @Override public LootItemConditionType getType() { return LootRegistries.RANDOM_CHANCE; }
}
