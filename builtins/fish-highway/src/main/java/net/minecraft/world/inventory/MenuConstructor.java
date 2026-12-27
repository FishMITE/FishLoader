package net.minecraft.world.inventory;

import net.minecraft.*;
import net.minecraft.world.inventory.*;

public interface MenuConstructor {
    AbstractContainerMenu createMenu(int id, InventoryPlayer inv, EntityPlayer player);
}
