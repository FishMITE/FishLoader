package net.neoforged.neoforge.common.crafting;

import net.minecraft.IInventory;
import net.minecraft.InventoryCrafting;

public interface IRecipeContainer {
    IInventory getCraftResult();
    InventoryCrafting getCraftMatrix();
}
