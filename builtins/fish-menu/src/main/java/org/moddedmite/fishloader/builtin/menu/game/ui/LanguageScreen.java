package org.moddedmite.fishloader.builtin.menu.game.ui;

import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiLanguage;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.Language;
import net.minecraft.LanguageManager;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 26.1-style Language selection screen replacing GuiLanguage.
 */
@SuppressWarnings("unchecked")
public final class LanguageScreen extends GuiLanguage {
    private static final int ID_DONE = 6;
    private static final int ITEM_H = 20;
    private static final int EXTRA_FOOTER_H = 48;

    private final GuiScreen parent;
    private final GameSettings settings;
    private final LanguageManager languageManager;
    private final ModernChrome chrome = new ModernChrome();
    private final List<Language> languages = new ArrayList<>();
    private GuiButton doneButton;
    private String screenTitle = "Language";
    private String warningText = "";

    public LanguageScreen(GuiScreen parent, GameSettings settings, LanguageManager languageManager) {
        super(parent, settings, languageManager);
        this.parent = parent;
        this.settings = settings;
        this.languageManager = languageManager;
    }

    @Override
    public void initGui() {
        refreshLabels();
        buttonList.clear();
        languages.clear();
        for (Object obj : languageManager.getLanguages()) {
            if (obj instanceof Language lang) {
                languages.add(lang);
            }
        }

        chrome.layout(width, height);
        chrome.listBottom = Math.max(chrome.listTop + 40, height - EXTRA_FOOTER_H);
        chrome.contentHeight = 12 + languages.size() * ITEM_H + 12;
        chrome.clampScroll();

        // Scroll current language into view on first open
        String activeCode = languageManager.getCurrentLanguage().getLanguageCode();
        for (int i = 0; i < languages.size(); i++) {
            if (languages.get(i).getLanguageCode().equals(activeCode)) {
                int itemCenter = 12 + i * ITEM_H + ITEM_H / 2;
                int viewH = chrome.listBottom - chrome.listTop;
                chrome.scrollY = itemCenter - viewH / 2.0;
                chrome.clampScroll();
                break;
            }
        }

        doneButton = new GuiButton(ID_DONE, (width - 200) / 2, height - 26, 200, 20, I18n.getString("gui.done"));
        buttonList.add(doneButton);
    }

    private void refreshLabels() {
        screenTitle = I18n.getString("options.language");
        warningText = I18n.getString("options.languageWarning");
        if (doneButton != null) {
            doneButton.displayString = I18n.getString("gui.done");
        }
    }

    private void selectLanguage(Language lang) {
        String current = languageManager.getCurrentLanguage().getLanguageCode();
        if (lang.getLanguageCode().equals(current)) return;

        languageManager.setCurrentLanguage(lang);
        settings.language = lang.getLanguageCode();
        mc.refreshResources();
        fontRenderer.setUnicodeFlag(languageManager.isCurrentLocaleUnicode());
        fontRenderer.setBidiFlag(languageManager.isCurrentLanguageBidirectional());
        settings.saveOptions();
        refreshLabels();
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
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        chrome.handleMouseWheel();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (chrome.startScrollbarDrag(mouseX, mouseY, button)) return;
        if (button == 0) {
            if (doneButton != null && doneButton.mousePressed(mc, mouseX, mouseY)) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                actionPerformed(doneButton);
                return;
            }
            if (chrome.isMouseInList(mouseY) && mouseX >= chrome.left && mouseX < chrome.left + ModernChrome.LIST_W) {
                int scroll = (int) Math.round(chrome.scrollY);
                int relY = mouseY - chrome.listTop + scroll - 12;
                if (relY >= 0) {
                    int idx = relY / ITEM_H;
                    if (idx >= 0 && idx < languages.size()) {
                        mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                        selectLanguage(languages.get(idx));
                        return;
                    }
                }
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (chrome.dragScrollbar(mouseY)) return;
        super.mouseClickMove(mouseX, mouseY, button, time);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (button == 0) chrome.releaseScrollbar();
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            settings.saveOptions();
            mc.displayGuiScreen(parent);
            return;
        }
        if (chrome.handleScrollKeys(code)) return;
        super.keyTyped(key, code);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);

        boolean inList = chrome.isMouseInList(mouseY);
        int scroll = (int) Math.round(chrome.scrollY);
        String activeCode = languageManager.getCurrentLanguage().getLanguageCode();
        boolean prevBidi = fontRenderer.getBidiFlag();

        chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);
        fontRenderer.setBidiFlag(true);
        for (int i = 0; i < languages.size(); i++) {
            int rowY = chrome.listTop + 12 + i * ITEM_H - scroll;
            if (rowY + ITEM_H < chrome.listTop || rowY > chrome.listBottom) continue;

            Language lang = languages.get(i);
            boolean selected = lang.getLanguageCode().equals(activeCode);
            boolean hovered = inList && mouseX >= chrome.left && mouseX < chrome.left + ModernChrome.LIST_W
                    && mouseY >= rowY && mouseY < rowY + ITEM_H;

            if (selected) {
                drawRect(chrome.left, rowY, chrome.left + ModernChrome.LIST_W, rowY + ITEM_H, 0xaa000000);
                // Crisp 1px white selection frame (MC 26.1 list entry selection)
                drawRect(chrome.left, rowY, chrome.left + ModernChrome.LIST_W, rowY + 1, 0xffffffff);
                drawRect(chrome.left, rowY + ITEM_H - 1, chrome.left + ModernChrome.LIST_W, rowY + ITEM_H, 0xffffffff);
                drawRect(chrome.left, rowY, chrome.left + 1, rowY + ITEM_H, 0xffffffff);
                drawRect(chrome.left + ModernChrome.LIST_W - 1, rowY, chrome.left + ModernChrome.LIST_W, rowY + ITEM_H, 0xffffffff);
            } else if (hovered) {
                drawRect(chrome.left, rowY, chrome.left + ModernChrome.LIST_W, rowY + ITEM_H, 0x33ffffff);
            }

            drawCenteredString(fontRenderer, lang.toString(), width / 2, rowY + 6, ModernChrome.TEXT_WHITE);
        }
        fontRenderer.setBidiFlag(prevBidi);
        chrome.endScissor();

        chrome.drawScrollbar(mouseX, mouseY);
        chrome.drawHeaderAndFooterChrome();
        chrome.drawTitle(fontRenderer, screenTitle);

        drawCenteredString(fontRenderer, "(" + warningText + ")", width / 2, chrome.listBottom + 6, ModernChrome.TEXT_MUTED);
        if (doneButton != null) {
            doneButton.xPosition = (width - 200) / 2;
            doneButton.yPosition = height - 26;
            doneButton.drawButton(mc, mouseX, mouseY);
        }
    }
}
