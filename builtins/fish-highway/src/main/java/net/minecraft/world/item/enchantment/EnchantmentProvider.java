package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;

public interface EnchantmentProvider {
    Codec<EnchantmentProvider> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.ENCHANTMENT_PROVIDER_TYPE.byNameCodec().dispatch(EnchantmentProvider::codec, type -> type));

    MapCodec<? extends EnchantmentProvider> codec();
    ItemEnchantments select(net.minecraft.core.HolderLookup.Provider registries, net.minecraft.ItemStack stack,
                            ItemEnchantments current, java.util.random.RandomGenerator random);
}
