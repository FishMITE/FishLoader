package net.neoforged.neoforge.registries;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.resources.ResourceKey;

public final class DeferredItem<T extends Item> extends DeferredHolder<Item, T> {
    DeferredItem(ResourceKey<Item> key) { super(key); }
    DeferredBlock<?> block;
    public DeferredBlock<?> blockDeclaration() { return block; }
    public T asItem() { return get(); }
    public ItemStack toStack() { return toStack(1); }
    public ItemStack toStack(int count) { return new ItemStack(asItem(), count); }
}
