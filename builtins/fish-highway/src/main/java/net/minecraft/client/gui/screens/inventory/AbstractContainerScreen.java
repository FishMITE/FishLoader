package net.minecraft.client.gui.screens.inventory;

import net.minecraft.*;
import net.minecraft.world.inventory.*;

public abstract class AbstractContainerScreen<M extends AbstractContainerMenu> extends GuiContainer implements MenuAccess<M> {
    protected final M menu;
    protected final String title;
    protected final InventoryPlayer inventory;
    protected AbstractContainerScreen(M menu, InventoryPlayer inventory, String title) {
        super(menu);
        this.menu = menu;
        this.inventory = inventory;
        this.title = title;
    }
    public M getMenu() { return menu; }
    protected void sendMenuButton(int id) {
        org.moddedmite.fishloader.builtin.highway.game.network.MenuSync.button(menu, id);
    }
}
