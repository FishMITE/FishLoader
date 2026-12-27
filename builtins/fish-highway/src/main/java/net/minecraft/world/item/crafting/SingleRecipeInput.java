package net.minecraft.world.item.crafting;

import net.minecraft.ItemStack;

public record SingleRecipeInput(ItemStack item) implements RecipeInput {
    public int size() { return 1; }
    public ItemStack getItem(int index) {
        if (index != 0) throw new IndexOutOfBoundsException(index);
        return item;
    }
}
