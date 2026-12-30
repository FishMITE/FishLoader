package net.minecraft.world.item.crafting;

import net.minecraft.InventoryCrafting;
import net.minecraft.ItemStack;

public record CraftingInput(InventoryCrafting grid, net.minecraft.EntityPlayer player) implements RecipeInput {
    public CraftingInput(InventoryCrafting grid) { this(grid, null); }
    public int size() { return grid.getSizeInventory(); }
    public ItemStack getItem(int index) { return grid.getStackInSlot(index); }
    public int width() { return size() == 4 ? 2 : 3; }
    public int height() { return size() / width(); }
    public ItemStack getItem(int x, int y) { return getItem(x + y * width()); }
    public int ingredientCount() {
        int count = 0;
        for (int i = 0; i < size(); i++) {
            var stack = getItem(i);
            if (stack != null && stack.stackSize > 0) count++;
        }
        return count;
    }
}
