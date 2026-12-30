package net.minecraft.commands.arguments.item;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.MutableDataComponentHolder;

public record ItemInput(Holder.Reference<Item> item, int metadata, DataComponentPatch components) {
    public ItemInput {
        components = components == null ? DataComponentPatch.EMPTY : components;
    }

    public ItemInput(Holder.Reference<Item> item) {
        this(item, 0, DataComponentPatch.EMPTY);
    }

    public ItemInput(Holder.Reference<Item> item, int metadata) {
        this(item, metadata, DataComponentPatch.EMPTY);
    }

    public Item getItem() {
        return this.item.value();
    }

    public ItemStack createItemStack(int count) {
        return this.createItemStack(count, false);
    }

    public ItemStack createItemStack(int count, boolean checkOverstack) {
        int amount = checkOverstack
                ? Math.min(count, Math.max(1, this.item.value().getItemStackLimit(this.metadata, 0)))
                : count;
        ItemStack stack = new ItemStack(this.item.value(), amount, this.metadata);
        if (!this.components.isEmpty() && stack instanceof MutableDataComponentHolder holder) {
            holder.applyComponents(this.components);
        }
        return stack;
    }
}
