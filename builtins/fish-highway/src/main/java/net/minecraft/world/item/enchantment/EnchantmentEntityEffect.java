package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;

public interface EnchantmentEntityEffect extends EnchantmentLocationBasedEffect {
    default void onChanged(EnchantmentContext context, boolean alreadyActive) {
        apply(context, context.owner());
    }
    default void onDeactivated(EnchantmentContext context) {}

    Codec<EnchantmentEntityEffect> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.ENCHANTMENT_ENTITY_EFFECT_TYPE.byNameCodec().dispatch(EnchantmentEntityEffect::codec, type -> type));

    MapCodec<? extends EnchantmentEntityEffect> codec();
    void apply(EnchantmentContext context, net.minecraft.Entity target);
}
