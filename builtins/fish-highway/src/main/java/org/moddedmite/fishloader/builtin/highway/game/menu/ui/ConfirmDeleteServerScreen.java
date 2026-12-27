package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import org.lwjgl.input.Keyboard;

/**
 * Minecraft 26.1-style server deletion confirmation screen with synchronized panorama.
 */
@SuppressWarnings("unchecked")
public final class ConfirmDeleteServerScreen extends GuiScreen {
    private static final int ID_DELETE = 0;
    private static final int ID_CANCEL = 1;

    private final MultiplayerScreen parent;
    private final String serverName;
    private final int deleteIndex;

    public ConfirmDeleteServerScreen(MultiplayerScreen parent, String serverName, int deleteIndex) {
        this.parent = parent;
        this.serverName = serverName == null ? "" : serverName;
        this.deleteIndex = deleteIndex;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        int y = Math.max(120, height / 6 + 96);
        buttonList.add(new GuiButton(ID_DELETE, width / 2 - 155, y, 150, 20, I18n.getString("selectServer.deleteButton")));
        buttonList.add(new GuiButton(ID_CANCEL, width / 2 + 5, y, 150, 20, I18n.getString("gui.cancel")));
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == ID_DELETE) {
            parent.onDeleteServerConfirmed(deleteIndex);
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, height, 0x66000000);
        } else {
            drawDefaultBackground();
        }

        drawCenteredString(fontRenderer, I18n.getString("selectServer.deleteQuestion"), width / 2, 70, ModernChrome.TEXT_WHITE);
        String warning = "'" + serverName + "' " + I18n.getString("selectServer.deleteWarning");
        drawCenteredString(fontRenderer, warning, width / 2, 90, ModernChrome.TEXT_MUTED);
        super.drawScreen(mouseX, mouseY, partialTick);
    }
}
