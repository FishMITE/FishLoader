package net.neoforged.neoforge.registries;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;

public final class DeferredItem<T extends Item> extends DeferredHolder<Item, T> {
    DeferredItem(ResourceKey<Item> key) { super(key); }
    private DeferredItem(ResourceKey<Item> key, boolean lookup) { super(key, lookup); }

    public static <T extends Item> DeferredItem<T> createItem(Identifier id) {
        return createItem(ResourceKey.create(Registries.ITEM, id));
    }

    public static <T extends Item> DeferredItem<T> createItem(ResourceKey<Item> key) {
        if (!key.isFor(Registries.ITEM)) throw new IllegalArgumentException("Foreign key " + key);
        return new DeferredItem<>(key, true);
    }
    DeferredBlock<?> block;
    public DeferredBlock<?> blockDeclaration() { return block; }
    public T asItem() { return get(); }
    public ItemStack toStack() { return toStack(1); }
    public ItemStack toStack(int count) { return new ItemStack(asItem(), count); }
}
