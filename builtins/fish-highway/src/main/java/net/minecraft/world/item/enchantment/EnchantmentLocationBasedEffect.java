package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;

public interface EnchantmentLocationBasedEffect {
    Codec<EnchantmentLocationBasedEffect> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE.byNameCodec().dispatch(EnchantmentLocationBasedEffect::codec, type -> type));

    MapCodec<? extends EnchantmentLocationBasedEffect> codec();
    void onChanged(EnchantmentContext context, boolean alreadyActive);
    void onDeactivated(EnchantmentContext context);
}
