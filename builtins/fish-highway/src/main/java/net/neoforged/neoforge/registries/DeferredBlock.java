package net.neoforged.neoforge.registries;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.ItemStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;

public class DeferredBlock<T extends Block> extends DeferredHolder<Block, T> implements ItemLike {
    protected DeferredBlock(ResourceKey<Block> key) { super(Registries.BLOCK, key); }

    public static <T extends Block> DeferredBlock<T> createBlock(Identifier id) {
        return createBlock(ResourceKey.create(Registries.BLOCK, id));
    }

    public static <T extends Block> DeferredBlock<T> createBlock(ResourceKey<Block> key) {
        return new DeferredBlock<>(key);
    }

    @Override
    public Item asItem() {
        return get().asItem();
    }

    public ItemStack toStack() {
        return toStack(1);
    }

    /**
     * Creates a new {@link ItemStack} with the given size from this {@link Block}
     *
     * @param count The size of the stack to create
     */
    public ItemStack toStack(int count) {
        ItemStack stack = asItem().getDefaultInstance();
        if (stack.isEmpty()) throw new IllegalStateException("Block does not have a corresponding item: " + this.key());
        stack.setCount(count);
        return stack;
    }
}
