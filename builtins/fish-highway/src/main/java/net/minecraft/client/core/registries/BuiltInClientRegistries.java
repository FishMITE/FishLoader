package net.minecraft.client.core.registries;

import net.minecraft.world.inventory.*;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.client.core.registries.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;

public final class BuiltInClientRegistries {
    public static final Registry<ScreenConstructor<?, ?>> MENU_SCREEN = new MappedRegistry<>(ClientRegistries.MENU_SCREEN);
    public static void validate() {
        var menus = net.minecraft.core.registries.BuiltInRegistries.MENU.keySet();
        if (!menus.equals(MENU_SCREEN.keySet()))
            throw new IllegalStateException("Menu bindings differ: " + menus + " vs " + MENU_SCREEN.keySet());
        MENU_SCREEN.freeze();
    }
}
