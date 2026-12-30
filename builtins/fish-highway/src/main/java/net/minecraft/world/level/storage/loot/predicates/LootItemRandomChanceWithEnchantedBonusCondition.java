package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootEnchantments;

/** Full 26.4 random_chance_with_enchanted_bonus condition (replaces legacy looting multiplier). */
public record LootItemRandomChanceWithEnchantedBonusCondition(
        float unenchantedChance, LevelBasedValue enchantedChance, Identifier enchantment
) implements LootItemCondition {
    public static final MapCodec<LootItemRandomChanceWithEnchantedBonusCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.floatRange(0.0F, 1.0F).fieldOf("unenchanted_chance").forGetter(LootItemRandomChanceWithEnchantedBonusCondition::unenchantedChance),
            LevelBasedValue.CODEC.fieldOf("enchanted_chance").forGetter(LootItemRandomChanceWithEnchantedBonusCondition::enchantedChance),
            Identifier.CODEC.fieldOf("enchantment").forGetter(LootItemRandomChanceWithEnchantedBonusCondition::enchantment)
    ).apply(i, LootItemRandomChanceWithEnchantedBonusCondition::new));

    public static LootItemCondition.Builder randomChanceAndLootingBoost(float base, float perLevel) {
        return () -> new LootItemRandomChanceWithEnchantedBonusCondition(
                base, new LevelBasedValue.Linear(base + perLevel, perLevel), Identifier.withDefaultNamespace("looting"));
    }

    @Override
    public boolean test(LootContext context) {
        int level = LootEnchantments.entityKillLevel(context, enchantment);
        float chance = level > 0 ? enchantedChance.calculate(level) : unenchantedChance;
        return context.getRandom().nextFloat() < chance;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.ATTACKING_ENTITY); }
    @Override public LootItemConditionType getType() { return LootRegistries.RANDOM_CHANCE_WITH_ENCHANTED_BONUS; }
}
