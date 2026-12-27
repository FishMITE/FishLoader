package net.minecraft.client.gui.screens;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.core.registries.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;

public final class MenuScreens {
    public interface ScreenConstructor<M extends AbstractContainerMenu, S extends GuiContainer & MenuAccess<M>> {
        S create(M menu, InventoryPlayer inventory, String title);
    }
    @SuppressWarnings("unchecked")
    public static <M extends AbstractContainerMenu> ScreenConstructor<M, ?> getConstructor(MenuType<M> type) {
        return (ScreenConstructor<M, ?>) BuiltInClientRegistries.MENU_SCREEN.getValue(
                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type));
    }
}
