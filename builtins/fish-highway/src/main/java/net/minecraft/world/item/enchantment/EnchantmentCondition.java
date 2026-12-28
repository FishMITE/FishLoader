package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;

public interface EnchantmentCondition {
    Codec<EnchantmentCondition> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.ENCHANTMENT_CONDITION_TYPE.byNameCodec().dispatch(EnchantmentCondition::codec, type -> type));

    MapCodec<? extends EnchantmentCondition> codec();
    boolean test(EnchantmentContext context);
}
