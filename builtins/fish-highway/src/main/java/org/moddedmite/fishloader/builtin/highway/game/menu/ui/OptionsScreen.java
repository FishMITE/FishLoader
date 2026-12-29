package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.EnumOptions;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiOptions;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.xiaoyu233.fml.video.VideoScreen;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 26.1-style Options screen with Header/Body/Footer layout,
 * synchronized title-screen panorama backdrop, top FOV + Difficulty row,
 * and categorized sub-screen grid.
 */
@SuppressWarnings("unchecked")
public final class OptionsScreen extends GuiOptions implements ScreenHooks.CachedButtons {
    private static final int ID_FOV = 10;
    private static final int ID_DIFFICULTY = 11;
    private static final int ID_SOUNDS = 100;
    private static final int ID_VIDEO = 101;
    private static final int ID_CONTROLS = 102;
    private static final int ID_LANGUAGE = 103;
    private static final int ID_CHAT = 104;
    private static final int ID_RESOURCE_PACKS = 105;
    private static final int ID_DONE = 200;

    private record Entry(GuiButton button, int contentY, String tooltip) {}

    private final GuiScreen parent;
    private final GameSettings settings;
    private final ModernChrome chrome = new ModernChrome();
    private final List<Entry> entries = new ArrayList<>();
    private final List<GuiButton> footerButtons = new ArrayList<>();
    private OptionSlider fovSlider;
    private GuiButton doneButton;

    public OptionsScreen(GuiScreen parent, GameSettings settings) {
        super(parent, settings);
        this.parent = parent;
        this.settings = settings;
    }

    @Override
    public void removeCachedButton(GuiButton button) {
        entries.removeIf(entry -> entry.button == button);
        footerButtons.removeIf(footer -> footer == button);
        if (doneButton == button) doneButton = null;
    }

    @Override
    public void initGui() {
        screenTitle = I18n.getString("options.title");
        buttonList.clear();
        entries.clear();
        footerButtons.clear();
        chrome.layout(width, height);

        int y = 14;

        // Top quick-access row: FOV slider + Difficulty
        fovSlider = new OptionSlider(ID_FOV, chrome.left, 0, ModernChrome.HALF_W, settings, EnumOptions.FOV);
        addEntry(fovSlider, y, null);

        GuiButton difficultyButton = new GuiButton(
                ID_DIFFICULTY,
                chrome.left + ModernChrome.HALF_W + ModernChrome.COL_GAP,
                0,
                ModernChrome.HALF_W,
                20,
                settings.getKeyBinding(EnumOptions.DIFFICULTY)
        );
        // MITE 196 enforces difficulty; keep it disabled like vanilla MITE GuiOptions and explain on hover.
        difficultyButton.enabled = false;
        addEntry(difficultyButton, y, tr("fish.options.difficulty.locked", "Difficulty is locked by MITE."));

        y += ModernChrome.ROW_H + 18;

        // Categorized sub-screen buttons (aligned with MC 26.1 OptionsScreen column order)
        addSubButton(ID_VIDEO, 0, y, I18n.getString("options.video"));
        addSubButton(ID_SOUNDS, 1, y, tr("fish.options.sounds", "Music & Sounds..."));
        y += ModernChrome.ROW_H;

        addSubButton(ID_LANGUAGE, 0, y, I18n.getString("options.language"));
        addSubButton(ID_CONTROLS, 1, y, I18n.getString("options.controls"));
        y += ModernChrome.ROW_H;

        addSubButton(ID_RESOURCE_PACKS, 0, y, tr("fish.options.resourcepacks", "Resource Packs..."));
        addSubButton(ID_CHAT, 1, y, tr("fish.options.chat", I18n.getString("options.chat.title")));
        y += ModernChrome.ROW_H + 10;

        chrome.contentHeight = y;
        chrome.clampScroll();

        doneButton = new GuiButton(ID_DONE, (width - 200) / 2, chrome.footerButtonY(), 200, 20, I18n.getString("gui.done"));
        footerButtons.add(doneButton);
        buttonList.add(doneButton);

        syncPositions();
    }

    private void addSubButton(int id, int col, int y, String label) {
        int x = chrome.left + col * (ModernChrome.HALF_W + ModernChrome.COL_GAP);
        addEntry(new GuiButton(id, x, 0, ModernChrome.HALF_W, 20, label), y, null);
    }

    private void addEntry(GuiButton button, int contentY, String tooltip) {
        entries.add(new Entry(button, contentY, tooltip));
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
        settings.saveOptions();
        switch (button.id) {
            case ID_SOUNDS -> mc.displayGuiScreen(new SoundOptionsScreen(this, settings));
            case ID_VIDEO -> mc.displayGuiScreen(new VideoScreen(this, settings));
            case ID_CONTROLS -> mc.displayGuiScreen(new ControlsScreen(this, settings));
            case ID_LANGUAGE -> mc.displayGuiScreen(new LanguageScreen(this, settings, mc.getLanguageManager()));
            case ID_CHAT -> mc.displayGuiScreen(new ChatOptionsScreen(this, settings));
            case ID_RESOURCE_PACKS -> mc.displayGuiScreen(new ResourcePackScreen(this, settings));
            case ID_DONE -> mc.displayGuiScreen(parent);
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
        if (chrome.startScrollbarDrag(mouseX, mouseY, button)) {
            return;
        }
        if (button == 0) {
            for (GuiButton footer : footerButtons) {
                if (footer.mousePressed(mc, mouseX, mouseY)) {
                    mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                    actionPerformed(footer);
                    return;
                }
            }
            if (chrome.isMouseInList(mouseY)) {
                for (Entry entry : entries) {
                    if (entry.button.mousePressed(mc, mouseX, mouseY)) {
                        if (entry.button != fovSlider) {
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
            if (fovSlider != null && fovSlider.dragging) {
                fovSlider.mouseReleased(mouseX, mouseY);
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
        boolean scrollable = chrome.maxScroll() > 0;
        if (scrollable) {
            chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);
        } else if (mc.theWorld != null) {
            drawRect(0, 0, width, height, 0x78000000);
        } else if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, height, 0x44000000);
        } else {
            drawDefaultBackground();
        }

        ScreenHooks.background(this);
        String hoveredTooltip = null;
        boolean inList = chrome.isMouseInList(mouseY);

        if (scrollable) {
            chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);
        }
        for (Entry entry : entries) {
            int by = entry.button.yPosition;
            if (scrollable && (by + 20 < chrome.listTop || by > chrome.listBottom)) continue;
            int mx = inList ? mouseX : -1;
            int my = inList ? mouseY : -1;
            entry.button.drawButton(mc, mx, my);
            if (inList && entry.tooltip != null && ModernChrome.isHovered(entry.button, ModernChrome.HALF_W, 20, mouseX, mouseY)) {
                hoveredTooltip = entry.tooltip;
            }
        }
        if (scrollable) {
            chrome.endScissor();
            chrome.drawScrollbar(mouseX, mouseY);
            chrome.drawHeaderAndFooterChrome();
        }
        chrome.drawTitle(fontRenderer, screenTitle);

        for (GuiButton footer : footerButtons) {
            footer.drawButton(mc, mouseX, mouseY);
        }

        if (hoveredTooltip != null && !chrome.draggingScroll && (fovSlider == null || !fovSlider.dragging)) {
            chrome.drawTooltip(fontRenderer, hoveredTooltip, mouseX, mouseY);
        }
    }

    static String tr(String key, String fallback) {
        String translated = I18n.getString(key);
        return (translated == null || translated.equals(key)) ? fallback : translated;
    }
}
