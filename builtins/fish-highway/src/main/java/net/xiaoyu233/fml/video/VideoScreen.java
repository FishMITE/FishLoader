package net.xiaoyu233.fml.video;

import net.minecraft.EnumOptions;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiVideoSettings;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import net.xiaoyu233.fml.FishLoader;
import net.xiaoyu233.fml.config.VideoOption;
import net.xiaoyu233.fml.config.VideoSettingsRegistry;
import net.xiaoyu233.fml.config.VideoSettingsRegistry.*;
import java.util.function.*;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.PanoramaBridge;
import org.moddedmite.fishloader.config.VideoSettings;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static net.minecraft.EnumOptions.*;
import static net.xiaoyu233.fml.config.VideoOption.*;

/**
 * Minecraft 26.1-inspired Video Settings screen using a full-screen header/footer layout,
 * categorized scrollable options list, native-style beveled widgets with white hover outlines,
 * interactive FPS slider, preset selector, and hover tooltips.
 */
@SuppressWarnings("unchecked")
public final class VideoScreen extends GuiVideoSettings implements ScreenHooks.CachedButtons {
    private static final int DONE = 200, RESET = 201, APPLY = 202, CLASSIC = 203, PRESET = 205;
    private static final int EXTENSION = 300;
    private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac");

    private static final int HEADER_H = 33;
    private static final int FOOTER_H = 33;
    private static final int LIST_W = 310;
    private static final int HALF_W = 150;
    private static final int COL_GAP = 10;
    private static final int ROW_H = 25;
    private static final int SECTION_H = 22;
    private static final int SCROLLBAR_W = 6;

    // Minecraft 26.1 color palette (modern translucent dark chrome + native widgets.png theme)
    private static final int TEXT_WHITE = 0xffffff;
    private static final int TEXT_MUTED = 0xa0a0a0;
    private static final int TEXT_HEADER = 0xe0e0e0;
    private static final int TEXT_WARN = 0xffd866;
    private static final int TEXT_ERROR = 0xff7b7b;

    private record Entry(GuiButton button, int width, int contentY, String tooltip) {}
    private record Section(String title, int contentY) {}

    /** Native-textured slider matching GuiSlider's widgets.png theme. */
    private final class Slider extends GuiButton {
        final Supplier<String> label;
        final int steps;
        final IntSupplier index;
        final IntConsumer select;

        Slider(int id, int x, Supplier<String> label, int steps, IntSupplier index, IntConsumer select) {
            super(id, x, 0, LIST_W, 20, label.get());
            this.label = label;
            this.steps = steps;
            this.index = index;
            this.select = select;
        }

        void drag(int mouseX) {
            float frac = (float) (mouseX - xPosition - 4) / (LIST_W - 8);
            select.accept(Math.clamp(Math.round(frac * (steps - 1)), 0, steps - 1));
            displayString = label.get();
            refreshState();
        }

        @Override
        protected int getHoverState(boolean hovered) {
            return 0;
        }

        @Override
        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            if (!drawButton) return;
            float frac = (float) index.getAsInt() / (float) (steps - 1);
            int handleX = xPosition + (int) (frac * (width - 8));
            boolean hover = dragging == this || (mouseX >= xPosition && mouseY >= yPosition
                    && mouseX < xPosition + width && mouseY < yPosition + height);
            int v = hover ? 86 : 66;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawTexturedModalRect(handleX, yPosition, 0, v, 4, 20);
            drawTexturedModalRect(handleX + 4, yPosition, 196, v, 4, 20);
        }
    }

    private final GameSettings settings;
    private EnumSet<VideoOption> draft = VideoOption.saved();
    private final List<Panel> panels = VideoSettingsRegistry.open();
    private final Map<Integer, Consumer<Boolean>> actions = new HashMap<>();
    private record Diagnostic(String label, Supplier<String> value) {}
    private final List<Diagnostic> diagnostics = new ArrayList<>();
    private static final int[] CAPS = {30, 60, 75, 90, 120, 144, 165, 180, 240, 360, 480, 0};
    private int cap = VideoSettings.FPS_LIMIT.get();
    private Slider dragging;
    private final List<Entry> listEntries = new ArrayList<>();
    private final List<Entry> footerEntries = new ArrayList<>();
    private final List<Section> sections = new ArrayList<>();
    private final Map<Integer, GuiButton> original = new HashMap<>();

    private int left, listTop, listBottom, contentHeight, diagnosticsY;
    private double scrollY;
    private boolean draggingScroll;
    private int dragStartMouseY;
    private double dragStartScrollY;
    private boolean failed, restart;

    private long frameWindowStart = System.nanoTime();
    private int frameCount;
    private String frameTiming = "...";
    private GuiButton applyButton;

    public VideoScreen(GuiScreen parent, GameSettings settings) {
        super(parent, settings);
        this.settings = settings;
    }

    private static String tr(String key) {
        return I18n.getString("fish.video." + key);
    }

    // Use the running backend, even after a pending renderer change or automatic fallback.
    private static void restrictOpenGL(List<?> buttons) {
        if (!Display.isVulkan()) return;
        for (Object item : buttons) {
            if (item instanceof GuiButton button && button.id == ADVANCED_OPENGL.returnEnumOrdinal()) {
                button.enabled = false;
            }
        }
    }

    @Override
    public void removeCachedButton(GuiButton button) {
        listEntries.removeIf(entry -> entry.button == button);
        footerEntries.removeIf(entry -> entry.button == button);
    }

    @Override
    public void initGui() {
        super.initGui();
        restrictOpenGL(buttonList);
        original.clear();
        for (Object item : buttonList) {
            GuiButton button = (GuiButton) item;
            original.put(button.id, button);
        }
        buttonList.clear();
        listEntries.clear();
        footerEntries.clear();
        sections.clear();

        actions.clear();
        diagnostics.clear();
        dragging = null;
        left = (width - LIST_W) / 2;
        listTop = HEADER_H;
        listBottom = Math.max(listTop + 40, height - FOOTER_H);

        int y = 8;

        // 1. Display
        y = addSection(tr("section.display"), y);
        addMite(USE_FULLSCREEN, 0, y, null);
        addMite(ENABLE_VSYNC, 1, y, null);
        y += ROW_H;

        Grid grid = new Grid(y);
        grid.slider(this::formatFpsLabel, tr("tip.fps"), CAPS.length, this::fpsIndex, i -> cap = CAPS[i]);
        for (Panel panel : panels) panel.display(grid);
        y = grid.finish();

        addMite(GAMMA, 0, y, null);
        addMite(ANAGLYPH, 1, y, null);
        y += ROW_H;

        // 2. Quality & Performance
        y = addSection(tr("section.quality"), y + 4);
        boolean canCyclePreset = !VULKAN.locked() || VULKAN.requested();
        GuiButton presetBtn = addWideButton(PRESET, y, tr("preset") + ": " + currentPresetName(),
                canCyclePreset ? tr("tip.preset") : tr("tip.locked"));
        presetBtn.enabled = canCyclePreset;
        y += ROW_H;

        addMite(GRAPHICS, 0, y, null);
        addMite(RENDER_DISTANCE, 1, y, null);
        y += ROW_H;

        addMite(AMBIENT_OCCLUSION, 0, y, null);
        addMite(PARTICLES, 1, y, null);
        y += ROW_H;

        addMite(RENDER_CLOUDS, 0, y, null);
        addMite(FRAMERATE_LIMIT, 1, y, null);
        y += ROW_H;

        // 3. Renderer & Engine
        y = addSection(tr("section.engine"), y + 4);
        grid = new Grid(y);
        coreOption(grid, VULKAN, "renderer");
        for (Panel panel : panels) panel.engine(grid, draft.contains(VULKAN));
        if (MAC) coreOption(grid, METAL, "metal");
        y = grid.finish();
        addMite(ADVANCED_OPENGL, 0, y, Display.isVulkan() ? tr("tip.vulkan_disabled") : null);
        addMite(USE_SERVER_TEXTURES, 1, y, null);
        y += ROW_H;

        grid = new Grid(y);
        for (Panel panel : panels) {
            panel.sections(grid, draft.contains(VULKAN));
            panel.diagnostics((label, value) -> diagnostics.add(new Diagnostic(label, value)));
        }
        y = grid.finish();

        // 5. Interface
        y = addSection(tr("section.interface"), y + 4);
        addMite(GUI_SCALE, 0, y, null);
        addMite(VIEW_BOBBING, 1, y, null);
        y += ROW_H;

        addWideButton(CLASSIC, y, tr("classic"), null);
        y += ROW_H;

        // 6. Diagnostics
        y = addSection(tr("section.diagnostics"), y + 4);
        diagnosticsY = y;
        int diagRows = diagnosticRows();
        y += diagRows * 14 + 14;

        contentHeight = y + 8;
        clampScroll();

        // Footer bar: Reset Loader | Apply | Done
        int footerY = listBottom + (FOOTER_H - 20) / 2;
        int btnW = 100;
        int gap = 5;
        addFooterButton(RESET, left, footerY, btnW, tr("reset"));
        applyButton = addFooterButton(APPLY, left + btnW + gap, footerY, btnW, tr("apply"));
        addFooterButton(DONE, left + (btnW + gap) * 2, footerY, btnW, I18n.getString("gui.done"));

        refreshState();
        syncPositions();
    }

    private int addSection(String title, int y) {
        sections.add(new Section(title, y));
        return y + SECTION_H;
    }

    private void addMite(EnumOptions option, int col, int contentY, String tooltip) {
        GuiButton button = original.get(option.returnEnumOrdinal());
        if (button == null) return;
        button.xPosition = left + col * (HALF_W + COL_GAP);
        buttonList.add(button);
        listEntries.add(new Entry(button, HALF_W, contentY, tooltip));
    }

    private GuiButton addWideButton(int id, int contentY, String label, String tooltip) {
        GuiButton button = new GuiButton(id, left, 0, LIST_W, 20, label);
        buttonList.add(button);
        listEntries.add(new Entry(button, LIST_W, contentY, tooltip));
        return button;
    }

    // Defer the first half of a row until a second control arrives. An unmatched
    // control fills its row, including before a heading, slider or native control.
    private final class Grid implements Controls {
        private int y;
        private Consumer<Integer> pending;

        Grid(int y) { this.y = y; }

        public String translate(String key) { return I18n.getString(key); }

        public int finish() {
            if (pending != null) {
                pending.accept(-1);
                pending = null;
                y += ROW_H;
            }
            return y;
        }

        public void section(String title) { y = addSection(title, finish() + 4); }

        public void button(String label, String tip, boolean wide, boolean enabled, Consumer<Boolean> action) {
            int id = EXTENSION + actions.size();
            actions.put(id, action);
            Consumer<Integer> place = col -> {
                int w = col < 0 ? LIST_W : HALF_W;
                int x = left + Math.max(0, col) * (HALF_W + COL_GAP);
                GuiButton button = new GuiButton(id, x, 0, w, 20, fit(label, w - 10));
                button.enabled = enabled;
                buttonList.add(button);
                listEntries.add(new Entry(button, w, y, tip));
            };
            if (wide) {
                finish();
                place.accept(-1);
            } else if (pending == null) {
                pending = place;
                return;
            } else {
                pending.accept(0);
                pending = null;
                place.accept(1);
            }
            y += ROW_H;
        }

        public void slider(Supplier<String> label, String tip, int steps, IntSupplier index, IntConsumer select) {
            if (steps < 2) throw new IllegalArgumentException("A slider needs two or more steps");
            finish();
            int id = EXTENSION + actions.size();
            actions.put(id, reverse -> {});
            Slider slider = new Slider(id, left, label, steps, index, select);
            buttonList.add(slider);
            listEntries.add(new Entry(slider, LIST_W, y, tip));
            y += ROW_H;
        }
    }

    private void coreOption(Grid grid, VideoOption option, String key) {
        boolean on = draft.contains(option);
        String value = I18n.getString(on ? "options.on" : "options.off");
        if (option == VULKAN) value = !on ? "OpenGL" : forcedVulkan() ? "Vulkan" : tr("auto");
        grid.button(tr(key) + ": " + value, tr(option.locked() ? "tip.locked" : "tip." + key),
                false, !option.locked() && supported(option) && (option == VULKAN || draft.contains(VULKAN)),
                reverse -> { if (!draft.remove(option)) draft.add(option); });
    }

    private GuiButton addFooterButton(int id, int x, int y, int w, String label) {
        GuiButton button = new GuiButton(id, x, y, w, 20, label);
        buttonList.add(button);
        footerEntries.add(new Entry(button, w, y, null));
        return button;
    }

    private int diagnosticRows() {
        return (Display.fallbackReason() == null ? 6 : 7) + diagnostics.size();
    }

    private void refreshState() {
        if (applyButton != null)
            applyButton.enabled = cap != VideoSettings.FPS_LIMIT.get() || !draft.equals(VideoOption.saved()) || panels.stream().anyMatch(Panel::changed);
        restart = panels.stream().anyMatch(Panel::restartRequired);
        for (VideoOption option : VideoOption.values()) restart |= option.requested() != draft.contains(option);
    }

    private void syncPositions() {
        int scroll = (int) Math.round(scrollY);
        for (Entry entry : listEntries) {
            entry.button.yPosition = listTop + entry.contentY - scroll;
        }
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - (listBottom - listTop));
    }

    private void clampScroll() {
        int max = maxScroll();
        if (scrollY < 0) scrollY = 0;
        if (scrollY > max) scrollY = max;
    }

    private String formatFpsLabel() {
        return tr("fps") + ": " + (cap <= 0 ? tr("unlimited") : cap + " FPS");
    }

    private int fpsIndex() {
        if (cap <= 0) return CAPS.length - 1;
        int best = 0;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < CAPS.length - 1; i++) {
            int diff = Math.abs(CAPS[i] - cap);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    private boolean supported(VideoOption option) {
        return switch (option) {
            case METAL -> MAC && (!Display.isVulkan() || Display.metalAvailable());
            default -> true;
        };
    }

    private EnumSet<VideoOption> preset(int index) {
        EnumSet<VideoOption> result = draft.clone();
        for (VideoOption option : VideoOption.values()) {
            if (option.locked()) continue;
            boolean enabled = index == 2 || index == 1 && option == VULKAN;
            if (enabled && supported(option) && (option == VULKAN || result.contains(VULKAN))) result.add(option);
            else result.remove(option);
        }
        return result;
    }

    private int activePresetIndex() {
        for (int i = 0; i < 3; i++) {
            boolean available = !VULKAN.locked() || VULKAN.requested() == (i != 0);
            Preset preset = Preset.values()[i];
            if (available && preset(i).equals(draft) && panels.stream().allMatch(panel -> panel.matches(preset))) return i;
        }
        return -1;
    }

    private String currentPresetName() {
        return switch (activePresetIndex()) {
            case 0 -> tr("compatible");
            case 1 -> tr("balanced");
            case 2 -> tr("performance");
            default -> tr("custom");
        };
    }

    private void cyclePreset() {
        int min = VULKAN.locked() && VULKAN.requested() ? 1 : 0;
        int cur = activePresetIndex();
        int next;
        if (cur < 0) {
            next = min == 0 ? 1 : min;
        } else if (isShiftKeyDown()) {
            next = cur <= min ? 2 : cur - 1;
        } else {
            next = cur >= 2 ? min : cur + 1;
        }
        draft = preset(next);
        for (Panel panel : panels) panel.preset(Preset.values()[next]);
    }

    private boolean apply() {
        try {
            var edits = VideoOption.edits(draft);
            edits.set(VideoSettings.FPS_LIMIT, cap);
            for (Panel panel : panels) panel.collect(edits);
            edits.save(VideoSettings.VIDEO);
            failed = false;
            return true;
        } catch (IOException | RuntimeException e) {
            FishLoader.LOGGER.error("Could not save video settings", e);
            failed = true;
            return false;
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && maxScroll() > 0) {
            scrollY -= Math.signum(wheel) * 24.0;
            clampScroll();
            syncPositions();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        syncPositions();
        if (mouseButton == 0) {
            int max = maxScroll();
            if (max > 0 && mouseY >= listTop && mouseY < listBottom) {
                int barX = left + LIST_W + 6;
                if (mouseX >= barX - 2 && mouseX <= barX + SCROLLBAR_W + 2) {
                    draggingScroll = true;
                    dragStartMouseY = mouseY;
                    int viewH = listBottom - listTop;
                    int thumbH = Math.max(24, (int) ((long) viewH * viewH / contentHeight));
                    int trackH = Math.max(1, viewH - thumbH);
                    int thumbY = listTop + (int) Math.round(scrollY / max * trackH);
                    if (mouseY < thumbY || mouseY > thumbY + thumbH) {
                        double ratio = (double) (mouseY - listTop - thumbH / 2) / trackH;
                        scrollY = Math.max(0, Math.min(max, ratio * max));
                        syncPositions();
                    }
                    dragStartScrollY = scrollY;
                    return;
                }
            }

            if (mouseY >= listTop && mouseY < listBottom) {
                for (Entry entry : listEntries) {
                    if (entry.button instanceof Slider slider && mouseX >= slider.xPosition
                            && mouseX < slider.xPosition + LIST_W && mouseY >= slider.yPosition
                            && mouseY < slider.yPosition + 20) {
                        dragging = slider;
                        slider.drag(mouseX);
                        mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                        return;
                    }
                }
            }
        }

        // Prevent clicks in the header/footer from hitting list buttons scrolled underneath them.
        boolean inList = mouseY >= listTop && mouseY < listBottom;
        for (Entry entry : listEntries) {
            entry.button.drawButton = inList;
        }
        try {
            super.mouseClicked(mouseX, mouseY, mouseButton);
        } finally {
            for (Entry entry : listEntries) {
                entry.button.drawButton = true;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (clickedMouseButton == 0) {
            if (draggingScroll) {
                int max = maxScroll();
                if (max > 0) {
                    int viewH = listBottom - listTop;
                    int thumbH = Math.max(24, (int) ((long) viewH * viewH / contentHeight));
                    int trackH = Math.max(1, viewH - thumbH);
                    scrollY = dragStartScrollY + (double) (mouseY - dragStartMouseY) * max / trackH;
                    clampScroll();
                    syncPositions();
                }
                return;
            }
            if (dragging != null) {
                dragging.drag(mouseX);
                return;
            }
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        if (which == 0) {
            draggingScroll = false;
            dragging = null;
        }
        super.mouseMovedOrUp(mouseX, mouseY, which);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        int id = button.id;
        if (id < 100) {
            super.actionPerformed(button);
            return;
        }
        if (id == PRESET) {
            cyclePreset();
        } else if (actions.containsKey(id)) {
            actions.get(id).accept(isShiftKeyDown());
        } else switch (id) {
            case RESET -> {
                draft = VideoOption.defaults();
                cap = VideoSettings.FPS_LIMIT.defaultValue();
                for (Panel panel : panels) panel.reset();
            }
            case APPLY -> {
                if (apply()) settings.saveOptions();
            }
            case DONE -> {
                if (apply()) super.actionPerformed(button);
                return;
            }
            case CLASSIC -> {
                mc.displayGuiScreen(!Display.isVulkan() ? new GuiVideoSettings(this, settings)
                        : new GuiVideoSettings(this, settings) {
                            @Override
                            public void initGui() {
                                super.initGui();
                                restrictOpenGL(buttonList);
                            }
                        });
                return;
            }
            default -> {
                return;
            }
        }
        initGui();
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            // Escape discards uncommitted loader edits. MITE controls retain their normal live behavior.
            super.actionPerformed(original.get(DONE));
            return;
        }
        if (maxScroll() > 0) {
            if (code == Keyboard.KEY_DOWN) {
                scrollY += ROW_H;
                clampScroll();
                syncPositions();
                return;
            }
            if (code == Keyboard.KEY_UP) {
                scrollY -= ROW_H;
                clampScroll();
                syncPositions();
                return;
            }
            if (code == Keyboard.KEY_NEXT) {
                scrollY += Math.max(ROW_H, (listBottom - listTop) - ROW_H);
                clampScroll();
                syncPositions();
                return;
            }
            if (code == Keyboard.KEY_PRIOR) {
                scrollY -= Math.max(ROW_H, (listBottom - listTop) - ROW_H);
                clampScroll();
                syncPositions();
                return;
            }
        }
        super.keyTyped(key, code);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        PanoramaBridge.Holder.tick(mc);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        syncPositions();
        drawBackdrop(mouseX, mouseY, partialTick);
        ScreenHooks.background(this);

        // Scrollable list area with scissor clipping
        String hoveredTooltip = null;
        boolean mouseInList = mouseY >= listTop && mouseY < listBottom;
        int scroll = (int) Math.round(scrollY);

        beginScissor(0, listTop, width, listBottom - listTop);
        for (Section section : sections) {
            int sy = listTop + section.contentY - scroll;
            if (sy + SECTION_H >= listTop && sy <= listBottom) {
                drawSectionHeader(section.title, sy);
            }
        }
        for (Entry entry : listEntries) {
            int by = entry.button.yPosition;
            if (by + 20 < listTop || by > listBottom) continue;
            int mx = mouseInList ? mouseX : -1;
            int my = mouseInList ? mouseY : -1;
            entry.button.drawButton(mc, mx, my);
            boolean hovered = mouseInList && mouseX >= entry.button.xPosition
                    && mouseX < entry.button.xPosition + entry.width
                    && mouseY >= by && mouseY < by + 20;
            if (hovered && entry.tooltip != null) {
                hoveredTooltip = entry.tooltip;
            }
        }
        drawDiagnosticsCard(listTop + diagnosticsY - scroll);
        endScissor();

        // Scrollbar
        drawScrollbar(mouseX, mouseY);

        // Header & footer chrome + separators
        drawHeaderAndFooterChrome();

        // Header title & status
        drawCenteredString(fontRenderer, screenTitle, width / 2, 12, TEXT_WHITE);
        if (failed || restart) {
            String status = tr(failed ? "error" : "restart");
            int sw = fontRenderer.getStringWidth(status);
            int sx = Math.min(width - sw - 12, left + LIST_W - sw);
            if (sx > width / 2 + fontRenderer.getStringWidth(screenTitle) / 2 + 12) {
                drawString(fontRenderer, status, sx, 12, failed ? TEXT_ERROR : TEXT_WARN);
            }
        }

        // Footer buttons
        for (Entry entry : footerEntries) {
            entry.button.drawButton(mc, mouseX, mouseY);
        }

        // Hover tooltip (rendered on top of everything)
        if (hoveredTooltip != null && dragging == null && !draggingScroll) {
            drawTooltip(hoveredTooltip, mouseX, mouseY);
        }
    }

    private void drawBackdrop(int mouseX, int mouseY, float partialTick) {
        if (mc.theWorld != null) {
            // MC 26.1 in-game translucent dark veil: world remains visible behind the menu
            drawRect(0, 0, width, listTop, 0x70000000);
            drawRect(0, listTop, width, listBottom, 0x8c000000);
            drawRect(0, listBottom, width, height, 0x70000000);
        } else if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, listTop, 0x55000000);
            drawRect(0, listTop, width, listBottom, 0x7a000000);
            drawRect(0, listBottom, width, height, 0x55000000);
        } else {
            drawDefaultBackground();
            drawRect(0, listTop, width, listBottom, 0x66000000);
        }
    }

    private void drawHeaderAndFooterChrome() {
        // Subtle drop shadow inside the top and bottom of the scrollable list (MC 1.20.5–26.1 list shadow)
        drawGradientRect(0, listTop, width, listTop + 4, 0x66000000, 0x00000000);
        drawGradientRect(0, listBottom - 4, width, listBottom, 0x00000000, 0x66000000);

        // Crisp 2px horizontal separators (MC 26.1 header_separator / footer_separator)
        drawRect(0, listTop - 2, width, listTop - 1, 0xaa000000);
        drawRect(0, listTop - 1, width, listTop, 0x38ffffff);

        drawRect(0, listBottom, width, listBottom + 1, 0x38ffffff);
        drawRect(0, listBottom + 1, width, listBottom + 2, 0xaa000000);
    }

    private void drawSectionHeader(String title, int y) {
        int textY = y + 7;
        int titleW = fontRenderer.getStringWidth(title);
        int center = width / 2;
        int lineY = textY + 4;
        int leftLineEnd = center - titleW / 2 - 8;
        int rightLineStart = center + titleW / 2 + 8;
        if (leftLineEnd > left) {
            drawRect(left, lineY, leftLineEnd, lineY + 1, 0x33ffffff);
        }
        if (rightLineStart < left + LIST_W) {
            drawRect(rightLineStart, lineY, left + LIST_W, lineY + 1, 0x33ffffff);
        }
        drawCenteredString(fontRenderer, title, center, textY, TEXT_HEADER);
    }

    private void drawScrollbar(int mouseX, int mouseY) {
        int max = maxScroll();
        if (max <= 0) return;

        int barX = left + LIST_W + 6;
        int viewH = listBottom - listTop;
        int thumbH = Math.max(24, (int) ((long) viewH * viewH / contentHeight));
        int trackH = Math.max(1, viewH - thumbH);
        int thumbY = listTop + (int) Math.round(scrollY / max * trackH);

        boolean hover = draggingScroll || (mouseX >= barX - 2 && mouseX <= barX + SCROLLBAR_W + 2
                && mouseY >= thumbY && mouseY <= thumbY + thumbH);

        // Track
        drawRect(barX, listTop, barX + SCROLLBAR_W, listBottom, 0x80000000);
        // Handle (MC modern scrollbar)
        drawRect(barX, thumbY, barX + SCROLLBAR_W, thumbY + thumbH, hover ? 0xffa8a8a8 : 0xff808080);
        drawRect(barX, thumbY, barX + SCROLLBAR_W - 1, thumbY + thumbH - 1, hover ? 0xffdcdcdc : 0xffc0c0c0);
    }

    private void drawDiagnosticsCard(int cardY) {
        long now = System.nanoTime();
        frameCount++;
        if (now - frameWindowStart >= 500_000_000L) {
            double millis = (now - frameWindowStart) / (frameCount * 1e6);
            frameTiming = String.format(Locale.ROOT, "%.2f ms / %.0f FPS", millis, 1000.0 / millis);
            frameWindowStart = now;
            frameCount = 0;
        }

        String fallback = Display.fallbackReason();
        int rows = diagnosticRows();
        int cardH = rows * 14 + 10;
        if (cardY + cardH < listTop || cardY > listBottom) return;

        drawRect(left, cardY, left + LIST_W, cardY + cardH, 0x99000000);
        drawRect(left + 1, cardY + 1, left + LIST_W - 1, cardY + cardH - 1, 0x44222222);

        String backend = Display.isVulkan() ? "Vulkan" : "OpenGL";
        drawDiagRow(cardY, 0, tr("active"), backend + " " + Display.getVersion(), TEXT_WHITE);
        drawDiagRow(cardY, 1, tr("device"), Display.getAdapter(), TEXT_WHITE);
        drawDiagRow(cardY, 2, tr("framebuffer"),
                Display.getFramebufferWidth() + " x " + Display.getFramebufferHeight(), TEXT_WHITE);
        drawDiagRow(cardY, 3, tr("presentation"), Display.presenter(), TEXT_WHITE);
        drawDiagRow(cardY, 4, tr("batch"),
                I18n.getString(Display.terrainBatching() ? "options.on" : "options.off"), TEXT_WHITE);
        drawDiagRow(cardY, 5, tr("timing"), frameTiming, TEXT_WHITE);
        int row = 6;
        for (Diagnostic diagnostic : diagnostics)
            drawDiagRow(cardY, row++, diagnostic.label(), diagnostic.value().get(), TEXT_WHITE);
        if (fallback != null) {
            String reason = fallback.contains("NoClassDefFoundError: org/lwjgl/") ? tr("fallback.help") : fallback;
            drawDiagRow(cardY, rows - 1, tr("fallback"), reason, TEXT_WARN);
        }
    }

    private void drawDiagRow(int cardY, int row, String label, String value, int valueColor) {
        int y = cardY + 6 + row * 14;
        drawString(fontRenderer, fit(label, 108), left + 8, y, TEXT_MUTED);
        drawString(fontRenderer, fit(value, 182), left + 120, y, valueColor);
    }

    private void drawTooltip(String text, int mouseX, int mouseY) {
        List<String> lines = fontRenderer.listFormattedStringToWidth(text, 200);
        if (lines.isEmpty()) return;

        int maxW = 0;
        for (String line : lines) {
            maxW = Math.max(maxW, fontRenderer.getStringWidth(line));
        }
        int boxW = maxW + 8;
        int boxH = lines.size() * 10 + 6;
        int x = mouseX + 12;
        int y = mouseY - 12;
        if (x + boxW > width - 6) x = Math.max(6, mouseX - boxW - 10);
        if (y + boxH > height - 6) y = height - boxH - 6;
        if (y < 6) y = 6;

        // Vanilla Minecraft tooltip frame
        int bg = 0xf0100010;
        int borderTop = 0x505000ff;
        int borderBottom = 0x5028007f;
        drawRect(x - 1, y - 2, x + boxW + 1, y + boxH + 2, bg);
        drawRect(x - 2, y - 1, x + boxW + 2, y + boxH + 1, bg);
        drawGradientRect(x - 1, y - 1, x, y + boxH + 1, borderTop, borderBottom);
        drawGradientRect(x + boxW, y - 1, x + boxW + 1, y + boxH + 1, borderTop, borderBottom);
        drawRect(x - 1, y - 1, x + boxW + 1, y, borderTop);
        drawRect(x - 1, y + boxH, x + boxW + 1, y + boxH + 1, borderBottom);

        for (int i = 0; i < lines.size(); i++) {
            drawString(fontRenderer, lines.get(i), x + 4, y + 4 + i * 10, TEXT_WHITE);
        }
    }

    private void beginScissor(int x, int y, int w, int h) {
        int targetW = Display.isVulkan() ? Display.getWidth() : Display.getFramebufferWidth();
        int targetH = Display.isVulkan() ? Display.getHeight() : Display.getFramebufferHeight();
        double sx = (double) targetW / width;
        double sy = (double) targetH / height;
        int x0 = (int) Math.floor(x * sx);
        int x1 = (int) Math.ceil((x + w) * sx);
        int y0 = (int) Math.floor((height - (y + h)) * sy);
        int y1 = (int) Math.ceil((height - y) * sy);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(Math.max(0, x0), Math.max(0, y0), Math.max(0, x1 - x0), Math.max(0, y1 - y0));
    }

    private void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    private String fit(String text, int max) {
        return fontRenderer.getStringWidth(text) <= max ? text : fontRenderer.trimStringToWidth(text, max - 10) + "...";
    }
}
