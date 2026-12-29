package net.neoforged.neoforge.registries.holdersets;

import net.minecraft.core.*;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

/** The nested codec uses the same registry snapshot as the outer set. */
public interface HolderSetType {
    <T> MapCodec<? extends ICustomHolderSet<T>> makeCodec(Registry<T> registry, Codec<HolderSet<T>> nested);
    <T> StreamCodec<RegistryFriendlyByteBuf, ? extends ICustomHolderSet<T>> makeStreamCodec(
            Registry<T> registry, StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> nested);
}
