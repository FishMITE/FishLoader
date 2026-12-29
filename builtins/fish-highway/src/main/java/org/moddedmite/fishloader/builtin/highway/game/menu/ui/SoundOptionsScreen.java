package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjglx.openal.AL;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.SoundOptions.Category;

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 26.1-style Music & Sounds screen with Master Volume top slider,
 * 2-column category volume sliders, and live OpenAL output device selector.
 */
@SuppressWarnings("unchecked")
public final class SoundOptionsScreen extends GuiScreen implements ScreenHooks.CachedButtons {
    private static final int ID_SLIDER_BASE = 100;
    private static final int ID_DEVICE = 150;
    private static final int ID_DONE = 200;

    private static final Category[] SUB_CATEGORIES = {
            Category.MUSIC,
            Category.RECORDS,
            Category.WEATHER,
            Category.BLOCKS,
            Category.HOSTILE,
            Category.NEUTRAL,
            Category.PLAYERS,
            Category.AMBIENT,
            Category.VOICE
    };

    private final class CategorySlider extends GuiButton {
        private final Category category;
        private float value;
        private boolean dragging;

        CategorySlider(int id, int x, int y, int width, Category category) {
            super(id, x, y, width, 20, "");
            this.category = category;
            this.value = SoundOptions.get(category);
            refreshLabel();
        }

        void refreshLabel() {
            String name = OptionsScreen.tr(category.langKey(), category.fallbackLabel);
            int pct = Math.round(value * 100.0F);
            String valStr = pct <= 0 ? I18n.getString("options.off") : pct + "%";
            displayString = ModernChrome.fit(fontRenderer, name + ": " + valStr, width - 10);
        }

        @Override
        protected int getHoverState(boolean hovered) {
            return 0;
        }

        @Override
        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            if (!drawButton) return;
            if (dragging) {
                updateFromMouse(mouseX);
            }
            int handleX = xPosition + (int) (value * (width - 8));
            boolean hover = dragging || (mouseX >= xPosition && mouseY >= yPosition
                    && mouseX < xPosition + width && mouseY < yPosition + height);
            int v = hover ? 86 : 66;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawTexturedModalRect(handleX, yPosition, 0, v, 4, 20);
            drawTexturedModalRect(handleX + 4, yPosition, 196, v, 4, 20);
        }

        @Override
        public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
            if (super.mousePressed(mc, mouseX, mouseY)) {
                dragging = true;
                updateFromMouse(mouseX);
                return true;
            }
            return false;
        }

        @Override
        public void mouseReleased(int mouseX, int mouseY) {
            if (dragging) {
                dragging = false;
                SoundOptions.save(settings);
                settings.saveOptions();
                if (mc != null && mc.sndManager != null) {
                    mc.sndManager.onSoundOptionsChanged();
                    mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                }
            }
        }

        private void updateFromMouse(int mouseX) {
            value = Math.max(0.0F, Math.min(1.0F, (float) (mouseX - (xPosition + 4)) / (float) Math.max(1, width - 8)));
            SoundOptions.set(category, value, settings);
            refreshLabel();
            if (mc != null && mc.sndManager != null && (category == Category.MASTER || category == Category.MUSIC || category == Category.RECORDS)) {
                mc.sndManager.onSoundOptionsChanged();
            }
        }
    }

    private record Entry(GuiButton button, int width, int contentY) {}

    private final GuiScreen parent;
    private final GameSettings settings;
    private final ModernChrome chrome = new ModernChrome();
    private final List<Entry> entries = new ArrayList<>();
    private final List<CategorySlider> sliders = new ArrayList<>();
    private final List<String> devices = new ArrayList<>();
    private GuiButton deviceButton;
    private GuiButton doneButton;
    private String screenTitle = "Music & Sounds";

    public SoundOptionsScreen(GuiScreen parent, GameSettings settings) {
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
        SoundOptions.ensureLoaded(settings);
        screenTitle = OptionsScreen.tr("fish.options.sounds.title", "Music & Sounds");
        buttonList.clear();
        entries.clear();
        sliders.clear();
        refreshDevices();
        chrome.layout(width, height);

        int y = 12;

        // Top full-width Master Volume slider (aligned with MC 26.1 SoundOptionsScreen)
        CategorySlider master = new CategorySlider(ID_SLIDER_BASE, chrome.left, 0, ModernChrome.LIST_W, Category.MASTER);
        addEntry(master, ModernChrome.LIST_W, y);
        sliders.add(master);
        y += ModernChrome.ROW_H + 4;

        // 2-column grid for all 9 sound categories
        for (int i = 0; i < SUB_CATEGORIES.length; i++) {
            Category cat = SUB_CATEGORIES[i];
            int col = i % 2;
            int x = chrome.left + col * (ModernChrome.HALF_W + ModernChrome.COL_GAP);
            CategorySlider slider = new CategorySlider(ID_SLIDER_BASE + 1 + i, x, 0, ModernChrome.HALF_W, cat);
            addEntry(slider, ModernChrome.HALF_W, y);
            sliders.add(slider);
            if (col == 1 || i == SUB_CATEGORIES.length - 1) {
                y += ModernChrome.ROW_H;
            }
        }

        y += 6;
        // Full-width OpenAL audio output device selector
        deviceButton = new GuiButton(ID_DEVICE, chrome.left, 0, ModernChrome.LIST_W, 20, "");
        updateDeviceLabel();
        addEntry(deviceButton, ModernChrome.LIST_W, y);
        y += ModernChrome.ROW_H + 10;

        chrome.contentHeight = y;
        chrome.clampScroll();

        doneButton = new GuiButton(ID_DONE, (width - 200) / 2, chrome.footerButtonY(), 200, 20, I18n.getString("gui.done"));
        buttonList.add(doneButton);
        syncPositions();
    }

    private void refreshDevices() {
        devices.clear();
        devices.add(""); // "" represents System Default
        for (String name : AL.listOutputDevices()) {
            if (!devices.contains(name)) {
                devices.add(name);
            }
        }
        String current = SoundOptions.getPreferredDevice();
        if (!current.isEmpty() && !devices.contains(current)) {
            devices.add(current);
        }
    }

    private void updateDeviceLabel() {
        if (deviceButton == null) return;
        String label = OptionsScreen.tr("fish.sound.device", "Device");
        String selected = SoundOptions.getPreferredDevice();
        String value = selected.isEmpty()
                ? OptionsScreen.tr("fish.sound.device.default", "System Default")
                : cleanDeviceName(selected);
        deviceButton.displayString = ModernChrome.fit(fontRenderer, label + ": " + value, ModernChrome.LIST_W - 12);
    }

    private static String cleanDeviceName(String raw) {
        if (raw.startsWith("OpenAL Soft on ")) {
            return raw.substring("OpenAL Soft on ".length());
        }
        return raw;
    }

    private void cycleDevice(boolean reverse) {
        refreshDevices();
        if (devices.isEmpty()) return;
        String current = SoundOptions.getPreferredDevice();
        int idx = devices.indexOf(current);
        if (idx < 0) idx = 0;
        int next = (idx + (reverse ? -1 : 1) + devices.size()) % devices.size();
        SoundOptions.setPreferredDevice(devices.get(next));
        SoundOptions.save(settings);
        updateDeviceLabel();
    }

    private void addEntry(GuiButton button, int width, int contentY) {
        entries.add(new Entry(button, width, contentY));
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
        if (button.id == ID_DEVICE) {
            cycleDevice(isShiftKeyDown());
        } else if (button.id == ID_DONE) {
            SoundOptions.save(settings);
            settings.saveOptions();
            mc.displayGuiScreen(parent);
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
                        if (entry.button == deviceButton) {
                            actionPerformed(deviceButton);
                            mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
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
            for (CategorySlider slider : sliders) {
                if (slider.dragging) {
                    slider.mouseReleased(mouseX, mouseY);
                }
            }
        }
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            SoundOptions.save(settings);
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
        int mx = inList ? mouseX : -1;
        int my = inList ? mouseY : -1;
        String hoveredTooltip = null;
        boolean draggingAny = chrome.draggingScroll;
        for (CategorySlider slider : sliders) {
            if (slider.dragging) draggingAny = true;
        }

        chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);
        for (Entry entry : entries) {
            if (entry.button.yPosition + 20 < chrome.listTop || entry.button.yPosition > chrome.listBottom) continue;
            entry.button.drawButton(mc, mx, my);
            if (inList && entry.button == deviceButton && ModernChrome.isHovered(deviceButton, entry.width, 20, mouseX, mouseY)) {
                String active = cleanDeviceName(AL.getActiveDeviceName());
                String baseTip = OptionsScreen.tr("fish.sound.device.tip", "Click to switch audio output device (Shift-click to reverse).");
                hoveredTooltip = active.isEmpty() ? baseTip : baseTip + "\n" + OptionsScreen.tr("fish.sound.device.active", "Active") + ": " + active;
            }
        }
        chrome.endScissor();

        chrome.drawScrollbar(mouseX, mouseY);
        chrome.drawHeaderAndFooterChrome();
        chrome.drawTitle(fontRenderer, screenTitle);
        if (doneButton != null) {
            doneButton.drawButton(mc, mouseX, mouseY);
        }
        if (hoveredTooltip != null && !draggingAny) {
            chrome.drawTooltip(fontRenderer, hoveredTooltip, mouseX, mouseY);
        }
    }
}
