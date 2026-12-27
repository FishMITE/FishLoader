package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.minecraft.ServerData;
import org.lwjgl.input.Keyboard;

/**
 * Minecraft 26.1-style Add / Edit Server screen with synchronized title-screen panorama.
 */
@SuppressWarnings("unchecked")
public final class EditServerScreen extends GuiScreen {
    private static final int ID_DONE = 0;
    private static final int ID_CANCEL = 1;
    private static final int ID_HIDE_ADDRESS = 2;

    private final MultiplayerScreen parent;
    private final ServerData serverData;
    private final int editIndex; // -1 when adding a new server

    private GuiTextField nameField;
    private GuiTextField addressField;
    private GuiButton doneButton;
    private GuiButton hideAddressButton;
    private int baseY;

    public EditServerScreen(MultiplayerScreen parent, ServerData serverData, int editIndex) {
        this.parent = parent;
        this.serverData = serverData;
        this.editIndex = editIndex;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();

        int centerX = width / 2;
        baseY = Math.max(58, height / 4 + 14);

        String curName = nameField != null ? nameField.getText() : (serverData.serverName == null ? "" : serverData.serverName);
        String curIp = addressField != null ? addressField.getText() : (serverData.serverIP == null ? "" : serverData.serverIP);

        nameField = new GuiTextField(fontRenderer, centerX - 100, baseY, 200, 20);
        nameField.setMaxStringLength(128);
        nameField.setFocused(true);
        nameField.setText(curName);

        addressField = new GuiTextField(fontRenderer, centerX - 100, baseY + 40, 200, 20);
        addressField.setMaxStringLength(128);
        addressField.setText(curIp);

        hideAddressButton = new GuiButton(ID_HIDE_ADDRESS, centerX - 100, baseY + 68, 200, 20, hideAddressLabel());
        doneButton = new GuiButton(ID_DONE, centerX - 100, baseY + 98, 200, 20, I18n.getString("addServer.add"));
        GuiButton cancelButton = new GuiButton(ID_CANCEL, centerX - 100, baseY + 122, 200, 20, I18n.getString("gui.cancel"));

        buttonList.add(hideAddressButton);
        buttonList.add(doneButton);
        buttonList.add(cancelButton);
        updateDoneState();
    }

    private String hideAddressLabel() {
        return I18n.getString("addServer.hideAddress") + ": "
                + I18n.getString(serverData.isHidingAddress() ? "gui.yes" : "gui.no");
    }

    private void updateDoneState() {
        if (doneButton != null && nameField != null && addressField != null) {
            doneButton.enabled = !nameField.getText().trim().isEmpty() && !addressField.getText().trim().isEmpty();
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        if (nameField != null) nameField.updateCursorCounter();
        if (addressField != null) addressField.updateCursorCounter();
    }

    private void submit() {
        if (doneButton == null || !doneButton.enabled) return;
        serverData.serverName = nameField.getText().trim();
        serverData.serverIP = addressField.getText().trim();
        if (editIndex < 0) {
            parent.onAddServerConfirmed(serverData);
        } else {
            parent.onEditServerConfirmed(editIndex, serverData);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == ID_HIDE_ADDRESS) {
            serverData.setHideAddress(!serverData.isHidingAddress());
            hideAddressButton.displayString = hideAddressLabel();
        } else if (button.id == ID_DONE) {
            submit();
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
        if (code == Keyboard.KEY_TAB) {
            boolean nameFocused = nameField.isFocused();
            nameField.setFocused(!nameFocused);
            addressField.setFocused(nameFocused);
            return;
        }
        if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
            submit();
            return;
        }
        nameField.textboxKeyTyped(key, code);
        addressField.textboxKeyTyped(key, code);
        updateDoneState();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (nameField != null) nameField.mouseClicked(mouseX, mouseY, button);
        if (addressField != null) addressField.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, height, 0x55000000);
        } else {
            drawDefaultBackground();
        }

        int centerX = width / 2;
        int nameY = baseY;
        int ipY = baseY + 40;

        String title = editIndex < 0
                ? OptionsScreen.tr("fish.multiplayer.add_title", "Add Server")
                : OptionsScreen.tr("fish.multiplayer.edit_title", "Edit Server Info");
        drawCenteredString(fontRenderer, title, centerX, 20, ModernChrome.TEXT_WHITE);
        drawString(fontRenderer, I18n.getString("addServer.enterName"), centerX - 100, nameY - 13, ModernChrome.TEXT_MUTED);
        drawString(fontRenderer, I18n.getString("addServer.enterIp"), centerX - 100, ipY - 13, ModernChrome.TEXT_MUTED);

        if (nameField != null) nameField.drawTextBox();
        if (addressField != null) addressField.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTick);
    }
}
