package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.EnumOptions;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 26.1-style Mouse Settings sub-screen (Sensitivity, Invert Mouse, Touchscreen Mode).
 */
@SuppressWarnings("unchecked")
public final class MouseSettingsScreen extends GuiScreen implements ScreenHooks.CachedButtons {
    private static final int ID_SENSITIVITY = 10;
    private static final int ID_INVERT = 11;
    private static final int ID_TOUCHSCREEN = 12;
    private static final int ID_DONE = 200;

    private record Entry(GuiButton button, int contentY) {}

    private final GuiScreen parent;
    private final GameSettings settings;
    private final ModernChrome chrome = new ModernChrome();
    private final List<Entry> entries = new ArrayList<>();
    private OptionSlider sensitivitySlider;
    private GuiButton invertButton;
    private GuiButton touchscreenButton;
    private GuiButton doneButton;
    private String screenTitle = "Mouse Settings";

    public MouseSettingsScreen(GuiScreen parent, GameSettings settings) {
        this.parent = parent;
        this.settings = settings;
    }

    @Override
    public void removeCachedButton(GuiButton button) {
        entries.removeIf(entry -> entry.button == button);
        if (doneButton == button) doneButton = null;
    }

    @Override
    public void initGui() {
        screenTitle = OptionsScreen.tr("fish.options.mouse.title", "Mouse Settings");
        buttonList.clear();
        entries.clear();
        chrome.layout(width, height);

        int y = 14;
        sensitivitySlider = new OptionSlider(ID_SENSITIVITY, chrome.left, 0, ModernChrome.HALF_W, settings, EnumOptions.SENSITIVITY);
        addEntry(sensitivitySlider, y);

        invertButton = new GuiButton(
                ID_INVERT,
                chrome.left + ModernChrome.HALF_W + ModernChrome.COL_GAP,
                0,
                ModernChrome.HALF_W,
                20,
                settings.getKeyBinding(EnumOptions.INVERT_MOUSE)
        );
        addEntry(invertButton, y);
        y += ModernChrome.ROW_H;

        touchscreenButton = new GuiButton(
                ID_TOUCHSCREEN,
                chrome.left,
                0,
                ModernChrome.HALF_W,
                20,
                settings.getKeyBinding(EnumOptions.TOUCHSCREEN)
        );
        addEntry(touchscreenButton, y);
        y += ModernChrome.ROW_H + 10;

        chrome.contentHeight = y;
        chrome.clampScroll();

        doneButton = new GuiButton(ID_DONE, (width - 200) / 2, chrome.footerButtonY(), 200, 20, I18n.getString("gui.done"));
        buttonList.add(doneButton);
        syncPositions();
    }

    private void addEntry(GuiButton button, int contentY) {
        entries.add(new Entry(button, contentY));
        buttonList.add(button);
    }

    private void syncPositions() {
        int scroll = (int) Math.round(chrome.scrollY);
        for (Entry entry : entries) {
            entry.button.yPosition = chrome.listTop + entry.contentY - scroll;
        }
        if (doneButton != null) {
            doneButton.xPosition = (width - 200) / 2;
            doneButton.yPosition = chrome.footerButtonY();
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        PanoramaBridge.Holder.tick(mc);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        switch (button.id) {
            case ID_INVERT -> {
                settings.setOptionValue(EnumOptions.INVERT_MOUSE, 1);
                invertButton.displayString = settings.getKeyBinding(EnumOptions.INVERT_MOUSE);
                settings.saveOptions();
            }
            case ID_TOUCHSCREEN -> {
                settings.setOptionValue(EnumOptions.TOUCHSCREEN, 1);
                touchscreenButton.displayString = settings.getKeyBinding(EnumOptions.TOUCHSCREEN);
                settings.saveOptions();
            }
            case ID_DONE -> {
                settings.saveOptions();
                mc.displayGuiScreen(parent);
            }
            default -> { }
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
        if (chrome.startScrollbarDrag(mouseX, mouseY, button)) return;
        if (button == 0) {
            if (doneButton != null && doneButton.mousePressed(mc, mouseX, mouseY)) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                actionPerformed(doneButton);
                return;
            }
            if (chrome.isMouseInList(mouseY)) {
                for (Entry entry : entries) {
                    if (entry.button.mousePressed(mc, mouseX, mouseY)) {
                        if (entry.button != sensitivitySlider) {
                            mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                            actionPerformed(entry.button);
                        }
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
            if (sensitivitySlider != null && sensitivitySlider.dragging) {
                sensitivitySlider.mouseReleased(mouseX, mouseY);
                settings.saveOptions();
            }
        }
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char key, int code) {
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
        chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);
        for (Entry entry : entries) {
            if (entry.button.yPosition + 20 < chrome.listTop || entry.button.yPosition > chrome.listBottom) continue;
            entry.button.drawButton(mc, inList ? mouseX : -1, inList ? mouseY : -1);
        }
        chrome.endScissor();

        chrome.drawScrollbar(mouseX, mouseY);
        chrome.drawHeaderAndFooterChrome();
        chrome.drawTitle(fontRenderer, screenTitle);
        if (doneButton != null) {
            doneButton.drawButton(mc, mouseX, mouseY);
        }
    }
}
