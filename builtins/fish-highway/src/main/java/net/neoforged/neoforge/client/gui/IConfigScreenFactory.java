package net.neoforged.neoforge.client.gui;

import net.minecraft.GuiScreen;
import net.neoforged.fml.IExtensionPoint;
import net.neoforged.fml.ModContainer;

/** Register from a client entrypoint. Return a fresh screen that navigates back to the supplied parent. */
@FunctionalInterface
public interface IConfigScreenFactory extends IExtensionPoint {
    @FunctionalInterface
    interface ValueEditor {
        GuiScreen create(GuiScreen parent, com.google.gson.JsonElement current,
                         java.util.function.Consumer<com.google.gson.JsonElement> apply);
    }

    final class Editors {
        private Editors() {}
        private static final java.util.Map<net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?>,ValueEditor>
                VALUES = new java.util.concurrent.ConcurrentHashMap<>();
    }

    static void registerEditor(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?> key, ValueEditor editor) {
        if (Editors.VALUES.putIfAbsent(key, editor) != null) throw new IllegalArgumentException("Duplicate value editor");
    }

    static ValueEditor editor(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?> key) {
        return key == null ? null : Editors.VALUES.get(key);
    }

    GuiScreen createScreen(ModContainer container, GuiScreen modListScreen);
}
