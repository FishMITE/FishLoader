package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.EnumChatFormatting;
import net.minecraft.EnumOptions;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiControls;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.KeyBinding;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 26.1-style Controls screen with top Mouse Settings / Touchscreen row
 * and a scrollable Key Binds list with conflict highlighting.
 */
@SuppressWarnings("unchecked")
public final class ControlsScreen extends GuiControls implements ScreenHooks.CachedButtons {
    private static final int ID_MOUSE_SETTINGS = 1000;
    private static final int ID_TOUCHSCREEN = 1001;
    private static final int ID_DONE = 2000;
    private static final int BIND_BTN_W = 90;

    private record KeyRow(int index, GuiButton button, int contentY) {}

    private final GuiScreen parent;
    private final GameSettings settings;
    private final ModernChrome chrome = new ModernChrome();
    private final List<KeyRow> keyRows = new ArrayList<>();
    private GuiButton mouseButton;
    private GuiButton touchscreenButton;
    private GuiButton doneButton;
    private int topRowY;
    private int keybindsSectionY;
    private int selectedKeyIndex = -1;

    public ControlsScreen(GuiScreen parent, GameSettings settings) {
        super(parent, settings);
        this.parent = parent;
        this.settings = settings;
    }

    @Override
    public void removeCachedButton(GuiButton button) {
        keyRows.removeIf(row -> row.button == button);
        if (mouseButton == button) mouseButton = null;
        if (touchscreenButton == button) touchscreenButton = null;
        if (doneButton == button) doneButton = null;
    }

    @Override
    public void initGui() {
        screenTitle = I18n.getString("controls.title");
        buttonList.clear();
        keyRows.clear();
        selectedKeyIndex = -1;
        chrome.layout(width, height);

        int y = 12;
        topRowY = y;
        mouseButton = new GuiButton(
                ID_MOUSE_SETTINGS,
                chrome.left,
                0,
                ModernChrome.HALF_W,
                20,
                OptionsScreen.tr("fish.options.mouse", "Mouse Settings...")
        );
        touchscreenButton = new GuiButton(
                ID_TOUCHSCREEN,
                chrome.left + ModernChrome.HALF_W + ModernChrome.COL_GAP,
                0,
                ModernChrome.HALF_W,
                20,
                settings.getKeyBinding(EnumOptions.TOUCHSCREEN)
        );
        buttonList.add(mouseButton);
        buttonList.add(touchscreenButton);
        y += ModernChrome.ROW_H + 4;

        keybindsSectionY = y;
        y += ModernChrome.SECTION_H + 2;

        KeyBinding[] bindings = settings.keyBindings;
        int bindX = chrome.left + ModernChrome.LIST_W - BIND_BTN_W;
        for (int i = 0; i < bindings.length; i++) {
            GuiButton bindButton = new GuiButton(i, bindX, 0, BIND_BTN_W, 20, settings.getOptionDisplayString(i));
            keyRows.add(new KeyRow(i, bindButton, y));
            buttonList.add(bindButton);
            y += ModernChrome.ROW_H;
        }
        y += 8;

        chrome.contentHeight = y;
        chrome.clampScroll();

        doneButton = new GuiButton(ID_DONE, (width - 200) / 2, chrome.footerButtonY(), 200, 20, I18n.getString("gui.done"));
        buttonList.add(doneButton);
        syncPositions();
        refreshKeyLabels();
    }

    private void syncPositions() {
        int scroll = (int) Math.round(chrome.scrollY);
        if (mouseButton != null) mouseButton.yPosition = chrome.listTop + topRowY - scroll;
        if (touchscreenButton != null) touchscreenButton.yPosition = chrome.listTop + topRowY - scroll;
        for (KeyRow row : keyRows) {
            row.button.yPosition = chrome.listTop + row.contentY - scroll;
        }
        if (doneButton != null) {
            doneButton.xPosition = (width - 200) / 2;
            doneButton.yPosition = chrome.footerButtonY();
        }
    }

    private void refreshKeyLabels() {
        KeyBinding[] bindings = settings.keyBindings;
        for (KeyRow row : keyRows) {
            int idx = row.index;
            if (idx == selectedKeyIndex) {
                row.button.displayString = EnumChatFormatting.WHITE + "> "
                        + EnumChatFormatting.YELLOW + "???"
                        + EnumChatFormatting.WHITE + " <";
                continue;
            }
            boolean conflict = hasConflict(bindings, idx);
            String label = settings.getOptionDisplayString(idx);
            row.button.displayString = conflict ? EnumChatFormatting.RED + label : label;
        }
    }

    private static boolean hasConflict(KeyBinding[] bindings, int index) {
        int code = bindings[index].keyCode;
        if (code == 0) return false;
        for (int i = 0; i < bindings.length; i++) {
            if (i != index && bindings[i].keyCode == code) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        PanoramaBridge.Holder.tick(mc);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == ID_MOUSE_SETTINGS) {
            selectedKeyIndex = -1;
            settings.saveOptions();
            mc.displayGuiScreen(new MouseSettingsScreen(this, settings));
        } else if (button.id == ID_TOUCHSCREEN) {
            selectedKeyIndex = -1;
            settings.setOptionValue(EnumOptions.TOUCHSCREEN, 1);
            touchscreenButton.displayString = settings.getKeyBinding(EnumOptions.TOUCHSCREEN);
            settings.saveOptions();
            refreshKeyLabels();
        } else if (button.id == ID_DONE) {
            selectedKeyIndex = -1;
            settings.saveOptions();
            mc.displayGuiScreen(parent);
        } else if (button.id >= 0 && button.id < settings.keyBindings.length) {
            selectedKeyIndex = button.id;
            refreshKeyLabels();
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (chrome.handleMouseWheel()) {
            syncPositions();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        syncPositions();
        if (selectedKeyIndex >= 0) {
            settings.setKeyBinding(selectedKeyIndex, -100 + button);
            selectedKeyIndex = -1;
            KeyBinding.resetKeyBindingArrayAndHash();
            settings.saveOptions();
            refreshKeyLabels();
            return;
        }
        if (chrome.startScrollbarDrag(mouseX, mouseY, button)) return;
        if (button == 0) {
            if (doneButton != null && doneButton.mousePressed(mc, mouseX, mouseY)) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                actionPerformed(doneButton);
                return;
            }
            if (chrome.isMouseInList(mouseY)) {
                if (mouseButton != null && mouseButton.mousePressed(mc, mouseX, mouseY)) {
                    mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                    actionPerformed(mouseButton);
                    return;
                }
                if (touchscreenButton != null && touchscreenButton.mousePressed(mc, mouseX, mouseY)) {
                    mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                    actionPerformed(touchscreenButton);
                    return;
                }
                for (KeyRow row : keyRows) {
                    if (row.button.mousePressed(mc, mouseX, mouseY)) {
                        mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                        actionPerformed(row.button);
                        return;
                    }
                }
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (chrome.dragScrollbar(mouseY)) {
            syncPositions();
            return;
        }
        super.mouseClickMove(mouseX, mouseY, button, time);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (button == 0) {
            chrome.releaseScrollbar();
        }
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (selectedKeyIndex >= 0) {
            if (code == Keyboard.KEY_ESCAPE) {
                selectedKeyIndex = -1;
            } else {
                settings.setKeyBinding(selectedKeyIndex, code);
                selectedKeyIndex = -1;
                KeyBinding.resetKeyBindingArrayAndHash();
                settings.saveOptions();
            }
            refreshKeyLabels();
            return;
        }
        if (code == Keyboard.KEY_ESCAPE) {
            settings.saveOptions();
            mc.displayGuiScreen(parent);
            return;
        }
        if (chrome.handleScrollKeys(code)) {
            syncPositions();
            return;
        }
        super.keyTyped(key, code);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        syncPositions();
        chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);

        boolean inList = chrome.isMouseInList(mouseY);
        int scroll = (int) Math.round(chrome.scrollY);
        int mx = inList ? mouseX : -1;
        int my = inList ? mouseY : -1;
        String hoveredTooltip = null;

        chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);
        if (mouseButton != null && mouseButton.yPosition + 20 >= chrome.listTop && mouseButton.yPosition <= chrome.listBottom) {
            mouseButton.drawButton(mc, mx, my);
        }
        if (touchscreenButton != null && touchscreenButton.yPosition + 20 >= chrome.listTop && touchscreenButton.yPosition <= chrome.listBottom) {
            touchscreenButton.drawButton(mc, mx, my);
        }

        int secY = chrome.listTop + keybindsSectionY - scroll;
        if (secY + ModernChrome.SECTION_H >= chrome.listTop && secY <= chrome.listBottom) {
            chrome.drawSectionHeader(fontRenderer, OptionsScreen.tr("fish.options.keybinds", "Key Binds"), secY);
        }

        KeyBinding[] bindings = settings.keyBindings;
        int labelMaxW = ModernChrome.LIST_W - BIND_BTN_W - 12;
        for (KeyRow row : keyRows) {
            int by = row.button.yPosition;
            if (by + 20 < chrome.listTop || by > chrome.listBottom) continue;
            if (inList && mouseX >= chrome.left && mouseX < chrome.left + ModernChrome.LIST_W && mouseY >= by - 1 && mouseY < by + 21) {
                chrome.drawRowHighlight(chrome.left - 2, by - 1, ModernChrome.LIST_W + 4, 22, false);
            }
            String desc = ModernChrome.fit(fontRenderer, settings.getKeyBindingDescription(row.index), labelMaxW);
            drawString(fontRenderer, desc, chrome.left + 4, by + 6, ModernChrome.TEXT_WHITE);
            row.button.drawButton(mc, mx, my);
            if (inList && ModernChrome.isHovered(row.button, BIND_BTN_W, 20, mouseX, mouseY) && row.index != selectedKeyIndex && hasConflict(bindings, row.index)) {
                hoveredTooltip = OptionsScreen.tr("fish.options.keybinds.conflict", "This key is bound to multiple actions.");
            }
        }
        chrome.endScissor();

        chrome.drawScrollbar(mouseX, mouseY);
        chrome.drawHeaderAndFooterChrome();
        chrome.drawTitle(fontRenderer, screenTitle);
        if (doneButton != null) {
            doneButton.drawButton(mc, mouseX, mouseY);
        }
        if (hoveredTooltip != null && !chrome.draggingScroll) {
            chrome.drawTooltip(fontRenderer, hoveredTooltip, mouseX, mouseY);
        }
    }
}
