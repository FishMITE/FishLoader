package net.minecraft.world.item.crafting;

import net.minecraft.InventoryCrafting;
import net.minecraft.ItemStack;

public record CraftingInput(InventoryCrafting grid, net.minecraft.EntityPlayer player) implements RecipeInput {
    public CraftingInput(InventoryCrafting grid) { this(grid, null); }
    public int size() { return grid.getSizeInventory(); }
    public ItemStack getItem(int index) { return grid.getStackInSlot(index); }
}
