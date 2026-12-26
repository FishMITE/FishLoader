package net.minecraft.commands.arguments.item;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;

public record ItemInput(Holder.Reference<Item> item, int metadata) {
    public ItemInput(Holder.Reference<Item> item) {
        this(item, 0);
    }

    public Item getItem() {
        return this.item.value();
    }

    public ItemStack createItemStack(int count) {
        return new ItemStack(this.item.value(), count, this.metadata);
    }
}
