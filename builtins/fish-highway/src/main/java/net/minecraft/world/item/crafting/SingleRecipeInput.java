package net.minecraft.world.item.crafting;

import net.minecraft.ItemStack;

public record SingleRecipeInput(ItemStack item, int heat) implements RecipeInput {
    public SingleRecipeInput(ItemStack item) { this(item, -1); }
    public int size() { return 1; }
    public ItemStack getItem(int index) {
        if (index != 0) throw new IndexOutOfBoundsException(index);
        return item;
    }
}
