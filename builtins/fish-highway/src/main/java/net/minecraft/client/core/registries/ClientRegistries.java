package net.minecraft.client.core.registries;

import net.minecraft.world.inventory.*;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.client.core.registries.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;

public final class ClientRegistries {
    public static final ResourceKey<Registry<ScreenConstructor<?, ?>>> MENU_SCREEN =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:menu_screen"));
}
