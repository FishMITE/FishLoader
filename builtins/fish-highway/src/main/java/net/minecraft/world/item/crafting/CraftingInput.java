package net.minecraft.world.item.crafting;

import net.minecraft.InventoryCrafting;
import net.minecraft.ItemStack;

public record CraftingInput(InventoryCrafting grid) implements RecipeInput {
    public int size() { return grid.getSizeInventory(); }
    public ItemStack getItem(int index) { return grid.getStackInSlot(index); }
}
