package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;

public interface EnchantmentValueEffect {
    Codec<EnchantmentValueEffect> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.ENCHANTMENT_VALUE_EFFECT_TYPE.byNameCodec().dispatch(EnchantmentValueEffect::codec, type -> type));

    MapCodec<? extends EnchantmentValueEffect> codec();
    float process(EnchantmentContext context, float value);
}
