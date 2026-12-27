package net.minecraft.world.item.crafting;

import net.minecraft.ItemStack;

public interface RecipeInput {
    ItemStack getItem(int index);
    int size();
    default boolean isEmpty() {
        for (int i = 0; i < size(); i++) {
            var stack = getItem(i);
            if (stack != null && stack.stackSize > 0) return false;
        }
        return true;
    }
}
