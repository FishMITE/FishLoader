package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.minecraft.ServerData;
import org.lwjgl.input.Keyboard;

/**
 * Minecraft 26.1-style Direct Connection screen with synchronized title-screen panorama.
 */
@SuppressWarnings("unchecked")
public final class DirectConnectScreen extends GuiScreen {
    private static final int ID_JOIN = 0;
    private static final int ID_CANCEL = 1;

    private final MultiplayerScreen parent;
    private final ServerData serverData;
    private GuiTextField addressField;
    private GuiButton joinButton;
    private int fieldY;

    public DirectConnectScreen(MultiplayerScreen parent, ServerData serverData) {
        this.parent = parent;
        this.serverData = serverData;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();

        int centerX = width / 2;
        fieldY = Math.max(80, height / 4 + 40);

        String existing = addressField != null ? addressField.getText() : (serverData.serverIP == null ? "" : serverData.serverIP);
        addressField = new GuiTextField(fontRenderer, centerX - 100, fieldY, 200, 20);
        addressField.setMaxStringLength(128);
        addressField.setFocused(true);
        addressField.setText(existing);

        int btnY = fieldY + 40;
        joinButton = new GuiButton(ID_JOIN, centerX - 100, btnY, 200, 20, I18n.getString("selectServer.select"));
        GuiButton cancelButton = new GuiButton(ID_CANCEL, centerX - 100, btnY + 24, 200, 20, I18n.getString("gui.cancel"));
        buttonList.add(joinButton);
        buttonList.add(cancelButton);
        updateJoinState();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        if (addressField != null) {
            addressField.updateCursorCounter();
        }
    }

    private void updateJoinState() {
        if (joinButton != null && addressField != null) {
            String text = addressField.getText().trim();
            joinButton.enabled = !text.isEmpty() && text.split(":").length > 0;
        }
    }

    private void connect() {
        if (joinButton == null || !joinButton.enabled) return;
        String ip = addressField.getText().trim();
        serverData.serverIP = ip;
        mc.gameSettings.lastServer = ip;
        mc.gameSettings.saveOptions();
        parent.joinServer(serverData);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == ID_JOIN) {
            connect();
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
            connect();
            return;
        }
        if (addressField != null && addressField.textboxKeyTyped(key, code)) {
            updateJoinState();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (addressField != null) {
            addressField.mouseClicked(mouseX, mouseY, button);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, height, 0x55000000);
        } else {
            drawDefaultBackground();
        }

        int centerX = width / 2;

        drawCenteredString(fontRenderer, I18n.getString("selectServer.direct"), centerX, 20, ModernChrome.TEXT_WHITE);
        drawString(fontRenderer, I18n.getString("addServer.enterIp"), centerX - 100, fieldY - 14, ModernChrome.TEXT_MUTED);

        if (addressField != null) {
            addressField.drawTextBox();
        }
        super.drawScreen(mouseX, mouseY, partialTick);
    }
}
