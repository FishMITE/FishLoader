package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.EnumOS;
import net.minecraft.GuiButton;
import net.minecraft.GuiRenameWorld;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.minecraft.ISaveFormat;
import net.minecraft.Util;
import net.minecraft.WorldInfo;
import org.lwjgl.Sys;
import org.lwjgl.input.Keyboard;

import java.io.File;
import java.io.IOException;

/**
 * Minecraft 26.1-style Edit / Rename World dialog with synchronized panorama
 * and a convenient Open World Folder button.
 */
@SuppressWarnings("unchecked")
public final class EditWorldScreen extends GuiRenameWorld {
    private static final int ID_SAVE = 0;
    private static final int ID_CANCEL = 1;
    private static final int ID_OPEN_FOLDER = 2;

    private final GuiScreen parent;
    private final String folderName;
    private final ModernChrome chrome = new ModernChrome();

    private GuiTextField nameField;
    private GuiButton saveButton;
    private int fieldX;
    private int fieldY;

    public EditWorldScreen(GuiScreen parent, String folderName) {
        super(parent, folderName);
        this.parent = parent;
        this.folderName = folderName;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();

        chrome.layout(width, height);

        ISaveFormat saveLoader = mc.getSaveLoader();
        WorldInfo info = saveLoader.getWorldInfo(folderName);
        String currentName = info != null ? info.getWorldName() : folderName;

        int cx = width / 2;
        fieldX = cx - 100;
        fieldY = Math.max(chrome.listTop + 34, height / 2 - 42);

        nameField = new GuiTextField(fontRenderer, fieldX, fieldY, 200, 20);
        nameField.setMaxStringLength(32);
        nameField.setFocused(true);
        nameField.setText(currentName);

        GuiButton openFolderButton = new GuiButton(ID_OPEN_FOLDER, cx - 100, fieldY + 38, 200, 20,
                I18n.getString("fish.singleplayer.open_folder"));

        int footerY = chrome.footerButtonY();
        saveButton = new GuiButton(ID_SAVE, cx - 154, footerY, 150, 20, I18n.getString("selectWorld.renameButton"));
        GuiButton cancelButton = new GuiButton(ID_CANCEL, cx + 4, footerY, 150, 20, I18n.getString("gui.cancel"));

        buttonList.add(openFolderButton);
        buttonList.add(saveButton);
        buttonList.add(cancelButton);
        updateSaveState();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        if (nameField != null) {
            nameField.updateCursorCounter();
        }
    }

    private void updateSaveState() {
        if (saveButton != null && nameField != null) {
            saveButton.enabled = !nameField.getText().trim().isEmpty();
        }
    }

    private void openWorldFolder() {
        File worldDir = new File(new File(mc.mcDataDir, "saves"), folderName);
        if (!worldDir.exists()) {
            worldDir = new File(mc.mcDataDir, "saves");
        }
        String path = worldDir.getAbsolutePath();
        if (Util.getOSType() == EnumOS.MACOS) {
            try {
                new ProcessBuilder("/usr/bin/open", path).start();
                return;
            } catch (IOException ignored) {
            }
        } else if (Util.getOSType() == EnumOS.WINDOWS) {
            try {
                new ProcessBuilder("cmd.exe", "/C", "start", "Open file", path).start();
                return;
            } catch (IOException ignored) {
            }
        }
        Sys.openURL("file://" + path);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;

        if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(parent);
        } else if (button.id == ID_OPEN_FOLDER) {
            openWorldFolder();
        } else if (button.id == ID_SAVE) {
            mc.getSaveLoader().renameWorld(folderName, nameField.getText().trim());
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (nameField != null && nameField.textboxKeyTyped(c, keyCode)) {
            updateSaveState();
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            if (saveButton != null && saveButton.enabled) {
                actionPerformed(saveButton);
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;

        if (nameField != null) {
            nameField.mouseClicked(mouseX, mouseY, button);
        }

        for (int i = 0; i < buttonList.size(); i++) {
            GuiButton btn = (GuiButton) buttonList.get(i);
            if (btn.mousePressed(mc, mouseX, mouseY)) {
                btn.playClickedSound(mc.sndManager);
                actionPerformed(btn);
                return;
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);
        chrome.drawHeaderAndFooterChrome();
        chrome.drawTitle(fontRenderer, I18n.getString("selectWorld.renameTitle"));

        drawString(fontRenderer, I18n.getString("selectWorld.enterName"),
                fieldX, fieldY - 12, ModernChrome.TEXT_HEADER);
        if (nameField != null) {
            nameField.drawTextBox();
        }
        drawString(fontRenderer, I18n.getString("selectWorld.resultFolder") + " " + folderName,
                fieldX, fieldY + 24, ModernChrome.TEXT_MUTED);

        for (Object obj : buttonList) {
            ((GuiButton) obj).drawButton(mc, mouseX, mouseY);
        }
    }
}
