package net.neoforged.neoforge.client.gui;

import net.minecraft.GuiScreen;
import net.neoforged.fml.IExtensionPoint;
import net.neoforged.fml.ModContainer;

/** Register from a client entrypoint. Return a fresh screen that navigates back to the supplied parent. */
@FunctionalInterface
public interface IConfigScreenFactory extends IExtensionPoint {
    GuiScreen createScreen(ModContainer container, GuiScreen modListScreen);
}
