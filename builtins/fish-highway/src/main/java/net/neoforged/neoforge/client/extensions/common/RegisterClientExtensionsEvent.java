package net.neoforged.neoforge.client.extensions.common;

import java.util.IdentityHashMap;
import java.util.Objects;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.core.Holder;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class RegisterClientExtensionsEvent extends Event implements IModBusEvent {
    static final class Registry<K, V> {
        private final IdentityHashMap<K, V> values = new IdentityHashMap<>();
        private final V fallback;
        Registry(V fallback) { this.fallback = fallback; }
        V get(K key) { return values.getOrDefault(key, fallback); }
        boolean contains(K key) { return values.containsKey(key); }

        void register(K key, V extension) {
            if (values.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(extension)) != null)
                throw new IllegalArgumentException("Duplicate client extensions for " + key);
        }
    }

    static final Registry<Block, IClientBlockExtensions> BLOCKS = new Registry<>(new IClientBlockExtensions() {});
    static final Registry<Item, IClientItemExtensions> ITEMS = new Registry<>(new IClientItemExtensions() {});
    static final Registry<MobEffect, IClientMobEffectExtensions> MOBEFFECTS = new Registry<>(new IClientMobEffectExtensions() {});
    static final Registry<Fluid, IClientFluidExtensions> FLUIDS = new Registry<>(new IClientFluidExtensions() {});

    public void registerBlock(IClientBlockExtensions extension, Block... values) {
        for (var value : values) BLOCKS.register(value, extension);
    }

    @SafeVarargs
    public final void registerBlock(IClientBlockExtensions extension, Holder<Block>... holders) {
        for (var holder : holders) BLOCKS.register(holder.value(), extension);
    }

    public boolean isBlockRegistered(Block value) { return BLOCKS.contains(value); }

    public void registerItem(IClientItemExtensions extension, Item... values) {
        for (var value : values) ITEMS.register(value, extension);
    }

    @SafeVarargs
    public final void registerItem(IClientItemExtensions extension, Holder<Item>... holders) {
        for (var holder : holders) ITEMS.register(holder.value(), extension);
    }

    public boolean isItemRegistered(Item value) { return ITEMS.contains(value); }

    public void registerMobEffect(IClientMobEffectExtensions extension, MobEffect... values) {
        for (var value : values) MOBEFFECTS.register(value, extension);
    }

    @SafeVarargs
    public final void registerMobEffect(IClientMobEffectExtensions extension, Holder<MobEffect>... holders) {
        for (var holder : holders) MOBEFFECTS.register(holder.value(), extension);
    }

    public boolean isMobEffectRegistered(MobEffect value) { return MOBEFFECTS.contains(value); }

    public void registerFluid(IClientFluidExtensions extension, Fluid... values) {
        for (var value : values) FLUIDS.register(value, extension);
    }

    @SafeVarargs
    public final void registerFluid(IClientFluidExtensions extension, Holder<Fluid>... holders) {
        for (var holder : holders) FLUIDS.register(holder.value(), extension);
    }

    public boolean isFluidRegistered(Fluid value) { return FLUIDS.contains(value); }
}
