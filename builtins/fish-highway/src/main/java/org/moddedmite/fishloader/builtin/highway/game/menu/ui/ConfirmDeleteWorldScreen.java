package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import org.lwjgl.input.Keyboard;

/**
 * Minecraft 26.1-style Delete World confirmation dialog with synchronized
 * panorama backdrop and clear warning copy.
 */
@SuppressWarnings("unchecked")
public final class ConfirmDeleteWorldScreen extends GuiScreen {
    private static final int ID_DELETE = 0;
    private static final int ID_CANCEL = 1;

    private final SelectWorldScreen parent;
    private final String worldDisplayName;
    private final String worldFileName;
    private final ModernChrome chrome = new ModernChrome();

    public ConfirmDeleteWorldScreen(SelectWorldScreen parent, String worldDisplayName, String worldFileName) {
        this.parent = parent;
        this.worldDisplayName = worldDisplayName;
        this.worldFileName = worldFileName;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        chrome.layout(width, height);

        int cx = width / 2;
        int btnY = Math.min(chrome.listBottom - 36, height / 2 + 24);
        buttonList.add(new GuiButton(ID_DELETE, cx - 154, btnY, 150, 20, I18n.getString("selectWorld.deleteButton")));
        buttonList.add(new GuiButton(ID_CANCEL, cx + 4, btnY, 150, 20, I18n.getString("gui.cancel")));
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == ID_DELETE) {
            parent.deleteConfirmed(worldFileName);
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);
        chrome.drawHeaderAndFooterChrome();
        chrome.drawTitle(fontRenderer, I18n.getString("selectWorld.delete"));

        int cx = width / 2;
        int cy = height / 2 - 28;
        drawCenteredString(fontRenderer, I18n.getString("selectWorld.deleteQuestion"),
                cx, cy, ModernChrome.TEXT_WHITE);
        drawCenteredString(fontRenderer,
                EnumChatFormatting.YELLOW + "'" + worldDisplayName + "'"
                        + EnumChatFormatting.RESET + " " + I18n.getString("selectWorld.deleteWarning"),
                cx, cy + 18, ModernChrome.TEXT_MUTED);

        for (Object obj : buttonList) {
            ((GuiButton) obj).drawButton(mc, mouseX, mouseY);
        }
    }
}
