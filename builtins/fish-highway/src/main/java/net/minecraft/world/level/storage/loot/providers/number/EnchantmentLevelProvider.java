package net.minecraft.world.level.storage.loot.providers.number;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

public record EnchantmentLevelProvider(LevelBasedValue amount) implements NumberProvider {
    public static final MapCodec<EnchantmentLevelProvider> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            LevelBasedValue.CODEC.fieldOf("amount").forGetter(EnchantmentLevelProvider::amount)
    ).apply(i, EnchantmentLevelProvider::new));

    public static EnchantmentLevelProvider forEnchantmentLevel(LevelBasedValue amount) {
        return new EnchantmentLevelProvider(amount);
    }

    @Override
    public float getFloat(LootContext context) {
        int level = context.hasParameter(LootContextParams.ENCHANTMENT_LEVEL)
                ? context.getParameter(LootContextParams.ENCHANTMENT_LEVEL) : 0;
        return amount.calculate(level);
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return Set.of(LootContextParams.ENCHANTMENT_LEVEL); }
    @Override public LootNumberProviderType getType() { return LootRegistries.ENCHANTMENT_LEVEL; }
}
