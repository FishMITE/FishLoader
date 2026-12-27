package net.minecraft.world;

import net.minecraft.*;
import net.minecraft.world.inventory.*;

public record SimpleMenuProvider(MenuConstructor factory, String title) implements MenuProvider {
    public String getDisplayName() { return title; }
    public AbstractContainerMenu createMenu(int id, InventoryPlayer inv, EntityPlayer viewer) {
        return factory.createMenu(id, inv, viewer);
    }
}
