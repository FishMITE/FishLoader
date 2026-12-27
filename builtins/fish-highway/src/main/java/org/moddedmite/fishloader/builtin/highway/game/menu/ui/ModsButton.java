package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GuiButton;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import org.moddedmite.fishloader.api.Loader;

public final class ModsButton extends GuiButton {
    private final GuiButton online;

    public ModsButton(GuiButton online) {
        super(4100, online.xPosition, online.yPosition,
                I18n.getStringParams("fish.mods.title", Loader.getInstance().getAllMods().size()));
        this.online = online;
    }

    @Override public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        width = online.drawButton ? 98 : 200;
        xPosition = online.xPosition + 200 - width;
        super.drawButton(mc, mouseX, mouseY);
    }
}
