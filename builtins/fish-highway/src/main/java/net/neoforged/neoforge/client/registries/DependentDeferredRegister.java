package net.neoforged.neoforge.client.registries;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.core.registries.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.neoforged.neoforge.registries.*;

public final class DependentDeferredRegister {
    public static MenuScreen createMenuScreens(String namespace) { return new MenuScreen(namespace); }
    public static final class MenuScreen extends DeferredRegister<ScreenConstructor<?, ?>> {
        private MenuScreen(String namespace) { super(ClientRegistries.MENU_SCREEN, namespace); }
        public <M extends AbstractContainerMenu, S extends GuiContainer & MenuAccess<M>>
        DeferredHolder<ScreenConstructor<?, ?>, ScreenConstructor<M,S>> registerScreen(
                DeferredHolder<MenuType<?>, MenuType<M>> holder, ScreenConstructor<M,S> factory) {
            if (!holder.getId().getNamespace().equals(getNamespace())) throw new IllegalArgumentException("Foreign menu");
            return register(holder.getId().getPath(), () -> factory);
        }
    }
}
