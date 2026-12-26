package net.neoforged.neoforge.registries;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.ItemBlock;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public final class DeferredBlock<T extends Block> extends DeferredHolder<Block, T> {
    DeferredBlock(ResourceKey<Block> key) { super(key); }
    Function<? super T, ? extends ItemBlock> form;
    DeferredItem<?> item;

    void publish(Supplier<T> factory) {
        if (form == null) Highway.registerBlockOnly(getId(), factory);
        else Highway.registerBlock(getId(), factory, form);
        form = null;
    }

    public DeferredItem<?> itemDeclaration() { return item; }

    public Item asItem() {
        return Highway.getBlockItem(get()).orElseThrow(() -> new IllegalStateException("No item for " + key()));
    }
    public ItemStack toStack() { return toStack(1); }
    public ItemStack toStack(int count) { return new ItemStack(asItem(), count); }
}
