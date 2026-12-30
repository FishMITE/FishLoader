package net.minecraft.data.worldgen;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

public interface BootstrapContext<T> {
    Holder.Reference<T> register(ResourceKey<T> key, T value);
    <U> net.minecraft.core.HolderGetter<U> lookup(ResourceKey<? extends Registry<U>> registry);
}
