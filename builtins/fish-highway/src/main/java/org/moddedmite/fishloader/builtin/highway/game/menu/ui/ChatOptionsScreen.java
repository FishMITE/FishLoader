package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.EnumOptions;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.ScreenChatOptions;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 26.1-style Chat & Multiplayer Settings screen replacing ScreenChatOptions.
 */
@SuppressWarnings("unchecked")
public final class ChatOptionsScreen extends ScreenChatOptions implements ScreenHooks.CachedButtons {
    private static final EnumOptions[] CHAT_OPTIONS = {
            EnumOptions.CHAT_VISIBILITY,
            EnumOptions.CHAT_COLOR,
            EnumOptions.CHAT_LINKS,
            EnumOptions.CHAT_OPACITY,
            EnumOptions.CHAT_LINKS_PROMPT,
            EnumOptions.CHAT_SCALE,
            EnumOptions.CHAT_HEIGHT_FOCUSED,
            EnumOptions.CHAT_HEIGHT_UNFOCUSED,
            EnumOptions.CHAT_WIDTH
    };
    private static final EnumOptions[] MULTIPLAYER_OPTIONS = {
            EnumOptions.SHOW_CAPE
    };
    private static final int ID_DONE = 200;

    private record Entry(GuiButton button, EnumOptions option, int contentY) {}

    private final GuiScreen parent;
    private final GameSettings settings;
    private final ModernChrome chrome = new ModernChrome();
    private final List<Entry> entries = new ArrayList<>();
    private final List<OptionSlider> sliders = new ArrayList<>();
    private GuiButton doneButton;
    private String screenTitle = "Chat Settings";
    private String multiplayerHeading = "Multiplayer Settings";
    private int multiplayerSectionY;

    public ChatOptionsScreen(GuiScreen parent, GameSettings settings) {
        super(parent, settings);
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
        screenTitle = I18n.getString("options.chat.title");
        multiplayerHeading = I18n.getString("options.multiplayer.title");
        buttonList.clear();
        entries.clear();
        sliders.clear();
        chrome.layout(width, height);

        int y = 12;
        y = addOptionGrid(CHAT_OPTIONS, y);
        y += 6;
        multiplayerSectionY = y;
        y += ModernChrome.SECTION_H + 2;
        y = addOptionGrid(MULTIPLAYER_OPTIONS, y);
        y += 10;

        chrome.contentHeight = y;
        chrome.clampScroll();

        doneButton = new GuiButton(ID_DONE, (width - 200) / 2, chrome.footerButtonY(), 200, 20, I18n.getString("gui.done"));
        buttonList.add(doneButton);
        syncPositions();
    }

    private int addOptionGrid(EnumOptions[] options, int startY) {
        int y = startY;
        for (int i = 0; i < options.length; i++) {
            EnumOptions opt = options[i];
            int col = i % 2;
            int x = chrome.left + col * (ModernChrome.HALF_W + ModernChrome.COL_GAP);
            GuiButton button;
            if (opt.getEnumFloat()) {
                OptionSlider slider = new OptionSlider(opt.returnEnumOrdinal(), x, 0, ModernChrome.HALF_W, settings, opt);
                sliders.add(slider);
                button = slider;
            } else {
                button = new GuiButton(opt.returnEnumOrdinal(), x, 0, ModernChrome.HALF_W, 20, settings.getKeyBinding(opt));
            }
            entries.add(new Entry(button, opt, y));
            buttonList.add(button);
            if (col == 1 || i == options.length - 1) {
                y += ModernChrome.ROW_H;
            }
        }
        return y;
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
        if (button.id == ID_DONE) {
            settings.saveOptions();
            mc.displayGuiScreen(parent);
            return;
        }
        for (Entry entry : entries) {
            if (entry.button == button && !entry.option.getEnumFloat()) {
                settings.setOptionValue(entry.option, 1);
                button.displayString = settings.getKeyBinding(entry.option);
                settings.saveOptions();
                return;
            }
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
                        if (!entry.option.getEnumFloat()) {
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
            boolean changed = false;
            for (OptionSlider slider : sliders) {
                if (slider.dragging) {
                    slider.mouseReleased(mouseX, mouseY);
                    changed = true;
                }
            }
            if (changed) settings.saveOptions();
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
        int scroll = (int) Math.round(chrome.scrollY);
        int mx = inList ? mouseX : -1;
        int my = inList ? mouseY : -1;

        chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);
        int secY = chrome.listTop + multiplayerSectionY - scroll;
        if (secY + ModernChrome.SECTION_H >= chrome.listTop && secY <= chrome.listBottom) {
            chrome.drawSectionHeader(fontRenderer, multiplayerHeading, secY);
        }
        for (Entry entry : entries) {
            int by = entry.button.yPosition;
            if (by + 20 < chrome.listTop || by > chrome.listBottom) continue;
            entry.button.drawButton(mc, mx, my);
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
