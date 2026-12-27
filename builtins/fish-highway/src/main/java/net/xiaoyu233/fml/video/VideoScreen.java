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
import net.xiaoyu233.fml.config.RtxOption;
import net.xiaoyu233.fml.config.RtxProfile;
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
public final class VideoScreen extends GuiVideoSettings {
    private static final int DONE = 200, RESET = 201, APPLY = 202, CLASSIC = 203, FPS = 204, PRESET = 205;
    private static final int RT_MODE = 206, RT_SCALE = 207;
    private static final int OPTION = 230, RTX_PROFILE = 300, RTX_OPTION = 301;
    private static final int[] CAPS = {30, 60, 75, 90, 120, 144, 165, 180, 240, 360, 480, 0};
    private static final String[] RT_MODES = RtxOption.INSTALLED
            ? new String[]{"off", "voxel", "water", "gi", "quality", "cinematic", "rtx"}
            : new String[]{"off", "voxel", "water", "gi", "quality", "cinematic"};
    private static final int[] RT_SCALES = {50, 67, 75, 85, 100};
    private static final boolean LIGHTING = org.lwjglx.graphics.LightingProgram.installed();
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
    private final class FpsSlider extends GuiButton {
        FpsSlider(int id, int x, int y, int w, String label) {
            super(id, x, y, w, 20, label);
        }

        @Override
        protected int getHoverState(boolean hovered) {
            return 0;
        }

        @Override
        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            if (!drawButton) return;
            float frac = (float) fpsIndex() / (float) (CAPS.length - 1);
            int handleX = xPosition + (int) (frac * (width - 8));
            boolean hover = draggingFps || (mouseX >= xPosition && mouseY >= yPosition
                    && mouseX < xPosition + width && mouseY < yPosition + height);
            int v = hover ? 86 : 66;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawTexturedModalRect(handleX, yPosition, 0, v, 4, 20);
            drawTexturedModalRect(handleX + 4, yPosition, 196, v, 4, 20);
        }
    }

    private final GameSettings settings;
    private EnumSet<VideoOption> draft = VideoOption.saved();
    private Map<RtxOption,String> rtxDraft = RtxOption.selection(false);
    private RtxProfile lastProfile;
    private String rtxMemory = "...";
    private String rtMode = VideoOption.rtModeSaved();
    private int rtScale = VideoOption.rtScaleSaved();
    private final List<Entry> listEntries = new ArrayList<>();
    private final List<Entry> footerEntries = new ArrayList<>();
    private final List<Section> sections = new ArrayList<>();
    private final Map<Integer, GuiButton> original = new HashMap<>();

    private int cap = VideoSettings.FPS_LIMIT.get();
    private int left, listTop, listBottom, contentHeight, diagnosticsY;
    private double scrollY;
    private boolean draggingScroll, draggingFps;
    private int dragStartMouseY;
    private double dragStartScrollY;
    private boolean failed, restart;

    private long frameWindowStart = System.nanoTime();
    private int frameCount;
    private String frameTiming = "...";
    private GuiButton fpsButton, applyButton;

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

        left = (width - LIST_W) / 2;
        listTop = HEADER_H;
        listBottom = Math.max(listTop + 40, height - FOOTER_H);

        int y = 8;

        // 1. Display
        y = addSection(tr("section.display"), y);
        addMite(USE_FULLSCREEN, 0, y, null);
        addMite(ENABLE_VSYNC, 1, y, null);
        y += ROW_H;

        fpsButton = new FpsSlider(FPS, left, 0, LIST_W, formatFpsLabel());
        buttonList.add(fpsButton);
        listEntries.add(new Entry(fpsButton, LIST_W, y, tr("tip.fps")));
        y += ROW_H;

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
        addLoaderOption(VULKAN, 0, y, "renderer", "tip.renderer");
        addLoaderOption(BATCH, 1, y, "batch", "tip.batch");
        y += ROW_H;

        if (LIGHTING) addLoaderOption(BUDGET, 0, y, "budget", "tip.budget");
        if (MAC) {
            addLoaderOption(METAL, 1, y, "metal", "tip.metal");
            y += ROW_H;
            addMite(ADVANCED_OPENGL, 0, y, Display.isVulkan() ? tr("tip.vulkan_disabled") : null);
            addMite(USE_SERVER_TEXTURES, 1, y, null);
        } else {
            addMite(ADVANCED_OPENGL, 1, y, Display.isVulkan() ? tr("tip.vulkan_disabled") : null);
            y += ROW_H;
            addMite(USE_SERVER_TEXTURES, 0, y, null);
        }
        y += ROW_H;

        if (LIGHTING) {
            // 4. Ray Tracing
            y = addSection(tr("section.raytracing"), y + 4);
            boolean rtVulkan = draft.contains(VULKAN);
            String rtModeTip = VideoOption.rtModeLocked() ? tr("tip.locked")
                    : !rtVulkan ? tr("tip.rt.requires_vulkan")
                    : "rtx".equals(rtMode) ? tr("tip.rt.rtx") : tr("tip.rt.mode");
            GuiButton rtModeBtn = addWideButton(RT_MODE, y,
                    tr("rt.mode") + ": " + formatRtMode(rtMode), rtModeTip);
            rtModeBtn.enabled = !VideoOption.rtModeLocked() && rtVulkan;
            y += ROW_H;

            if (rtVulkan && "cinematic".equalsIgnoreCase(rtMode)) {
                GuiButton rtScaleBtn = addWideButton(RT_SCALE, y,
                        tr("rt.render_scale") + ": " + rtScale + "%",
                        VideoOption.rtScaleLocked() ? tr("tip.locked") : tr("tip.rt.render_scale"));
                rtScaleBtn.enabled = !VideoOption.rtScaleLocked();
                y += ROW_H;

                List<VideoOption> rtOptions = VideoOption.rayTracingOptions();
                for (int i = 0; i < rtOptions.size(); i++) {
                    VideoOption option = rtOptions.get(i);
                    addLoaderOption(option, i % 2, y, option.key(), "tip." + option.key());
                    if (i % 2 == 1 || i == rtOptions.size() - 1) y += ROW_H;
                }
            }

            if (rtVulkan && RtxOption.INSTALLED && "rtx".equalsIgnoreCase(rtMode)) y = addRtxOptions(y);
        }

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

    private void addLoaderOption(VideoOption option, int col, int contentY, String key, String tipKey) {
        boolean on = draft.contains(option);
        String value = I18n.getString(on ? "options.on" : "options.off");
        if (option == VULKAN) value = !on ? "OpenGL" : forcedVulkan() ? "Vulkan" : tr("auto");
        GuiButton button = new GuiButton(OPTION + option.ordinal(), left + col * (HALF_W + COL_GAP), 0, HALF_W, 20,
                tr(key) + ": " + value);
        button.enabled = !option.locked() && supported(option) && option.available(draft, rtMode, rtScale);
        String tip = option.locked() ? tr("tip.locked") : tr(tipKey);
        buttonList.add(button);
        listEntries.add(new Entry(button, HALF_W, contentY, tip));
    }

    private GuiButton addFooterButton(int id, int x, int y, int w, String label) {
        GuiButton button = new GuiButton(id, x, y, w, 20, label);
        buttonList.add(button);
        footerEntries.add(new Entry(button, w, y, null));
        return button;
    }

    private int addRtxOptions(int y) {
        var profile = RtxProfile.match(rtxDraft);
        addWideButton(RTX_PROFILE, y, tr("rtx.profile") + ": " +
                (profile == null ? tr("custom") : tr("rtx." + profile.key)), tr("rtx.profile.tip"));
        y += ROW_H;
        String section = "";
        int col = 0;
        for (var option : RtxOption.values()) {
            if (!section.equals(option.group())) {
                section = option.group();
                y = addSection(tr("rtx." + section), y + 4 + col * ROW_H);
                col = 0;
            }
            String value = rtxDraft.get(option);
            value = switch (value) {
                case "false", "off" -> I18n.getString("options.off");
                case "true" -> I18n.getString("options.on");
                case "quality", "balanced", "performance", "photo", "extreme" -> tr("rtx." + value);
                case "dlaa" -> "DLAA";
                default -> value;
            };
            if (option == RtxOption.GRADE && !option.locked())
                value = tr(Boolean.parseBoolean(rtxDraft.get(option)) ? "rtx.film" : "rtx.natural");
            String label = tr("rtx." + option.key()) + ": " + value;
            GuiButton button = new GuiButton(RTX_OPTION + option.ordinal(), left + col * (HALF_W + COL_GAP),
                    0, HALF_W, 20, fit(label, HALF_W - 10));
            button.enabled = option.available(rtxDraft);
            String hint = option.locked() ? tr("tip.locked") : tr("rtx." + section + ".tip");
            buttonList.add(button);
            listEntries.add(new Entry(button, HALF_W, y, label + " (fish.rtx." + option.key() + ") " + hint));
            col ^= 1;
            if (col == 0) y += ROW_H;
        }
        return y + col * ROW_H;
    }

    private boolean showRtxStats() {
        return LIGHTING && RtxOption.INSTALLED && Display.isVulkan() && "rtx".equalsIgnoreCase(VideoOption.rtModeRequested());
    }

    private int diagnosticRows() {
        return (Display.fallbackReason() == null ? 6 : 7) + (LIGHTING ? 1 : 0) + (showRtxStats() ? 3 : 0);
    }

    private void refreshState() {
        if (fpsButton != null) fpsButton.displayString = formatFpsLabel();
        if (applyButton != null) {
            applyButton.enabled = (RtxOption.INSTALLED && RtxOption.changed(rtxDraft,false)) || !draft.equals(VideoOption.saved()) || cap != VideoSettings.FPS_LIMIT.get()
                    || !rtMode.equals(VideoOption.rtModeSaved()) || rtScale != VideoOption.rtScaleSaved();
        }
        String requestedMode = VideoOption.rtModeRequested();
        boolean cinematicActive = "cinematic".equalsIgnoreCase(requestedMode) || "cinematic".equalsIgnoreCase(rtMode);
        restart = (RtxOption.INSTALLED && RtxOption.changed(rtxDraft,true)) || !rtMode.equals(requestedMode) || (cinematicActive && rtScale != VideoOption.rtScaleRequested());
        for (VideoOption option : VideoOption.values()) {
            if (option.isRayTracing() && !cinematicActive) continue;
            restart |= option.requested() != draft.contains(option);
        }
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

    private void setFpsFromMouse(int mouseX) {
        if (fpsButton == null) return;
        float frac = (float) (mouseX - (fpsButton.xPosition + 4)) / (float) (LIST_W - 8);
        frac = Math.max(0.0f, Math.min(1.0f, frac));
        int idx = Math.round(frac * (CAPS.length - 1));
        int next = CAPS[idx];
        if (next != cap) {
            cap = next;
            refreshState();
        }
    }

    private boolean supported(VideoOption option) {
        return switch (option) {
            case METAL -> MAC && (!Display.isVulkan() || Display.metalAvailable());
            case BATCH -> !Display.isVulkan() || Display.terrainBatchAvailable();
            default -> true;
        };
    }

    private EnumSet<VideoOption> preset(int index) {
        EnumSet<VideoOption> result = draft.clone();
        for (VideoOption option : VideoOption.values()) {
            if (option.locked() || option.isRayTracing()) continue;
            boolean enabled = index == 2 || index == 1 && (option == VULKAN || option == BATCH);
            if (enabled && supported(option) && (option == VULKAN || result.contains(VULKAN))) result.add(option);
            else result.remove(option);
        }
        return result;
    }

    private int activePresetIndex() {
        for (int i = 0; i < 3; i++) {
            boolean available = !VULKAN.locked() || VULKAN.requested() == (i != 0);
            if (available && preset(i).equals(draft)) return i;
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
    }

    private String formatRtMode(String mode) {
        return switch (mode.toLowerCase(Locale.ROOT)) {
            case "off" -> I18n.getString("options.off");
            case "voxel" -> tr("rt.mode.voxel");
            case "water" -> tr("rt.mode.water");
            case "gi" -> tr("rt.mode.gi");
            case "quality" -> tr("rt.mode.quality");
            case "cinematic" -> tr("rt.mode.cinematic");
            case "rtx" -> tr("rt.mode.rtx");
            default -> mode;
        };
    }

    private void cycleRtMode() {
        int cur = -1;
        for (int i = 0; i < RT_MODES.length; i++) {
            if (RT_MODES[i].equalsIgnoreCase(rtMode)) {
                cur = i;
                break;
            }
        }
        int next;
        if (cur < 0) next = 0;
        else if (isShiftKeyDown()) next = (cur + RT_MODES.length - 1) % RT_MODES.length;
        else next = (cur + 1) % RT_MODES.length;
        rtMode = RT_MODES[next];
    }

    private void cycleRtScale() {
        int cur = RT_SCALES.length - 1;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < RT_SCALES.length; i++) {
            int diff = Math.abs(RT_SCALES[i] - rtScale);
            if (diff < bestDiff) {
                bestDiff = diff;
                cur = i;
            }
        }
        int next = isShiftKeyDown()
                ? (cur + RT_SCALES.length - 1) % RT_SCALES.length
                : (cur + 1) % RT_SCALES.length;
        rtScale = RT_SCALES[next];
    }

    private boolean apply() {
        try {
            VideoOption.save(draft, cap, rtMode, rtScale, rtxDraft);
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
        int wheel = Mouse.getDWheel();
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

            if (mouseY >= listTop && mouseY < listBottom && fpsButton != null
                    && mouseX >= fpsButton.xPosition && mouseX < fpsButton.xPosition + LIST_W
                    && mouseY >= fpsButton.yPosition && mouseY < fpsButton.yPosition + 20) {
                draggingFps = true;
                setFpsFromMouse(mouseX);
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                return;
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
            if (draggingFps) {
                setFpsFromMouse(mouseX);
                return;
            }
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        if (which == 0) {
            draggingScroll = false;
            draggingFps = false;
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
        } else if (id == RT_MODE) {
            cycleRtMode();
        } else if (id == RT_SCALE) {
            cycleRtScale();
        } else if (id == RTX_PROFILE) {
            var profile = RtxProfile.match(rtxDraft);
            if (profile == null) profile = lastProfile;
            var profiles = RtxProfile.values();
            int step = isShiftKeyDown() ? -1 : 1;
            int index = profile == null ? (step > 0 ? 0 : profiles.length - 1)
                    : Math.floorMod(profile.ordinal() + step, profiles.length);
            lastProfile = profiles[index];
            lastProfile.apply(rtxDraft);
        } else if (id >= RTX_OPTION && id < RTX_OPTION + RtxOption.values().length) {
            lastProfile = null;
            var option = RtxOption.values()[id - RTX_OPTION];
            rtxDraft.put(option, option.cycle(rtxDraft.get(option), isShiftKeyDown()));
        } else if (id >= OPTION && id < OPTION + VideoOption.values().length) {
            VideoOption option = VideoOption.values()[id - OPTION];
            if (!draft.remove(option)) draft.add(option);
        } else switch (id) {
            case RESET -> {
                var defaults = VideoOption.defaults();
                if (!LIGHTING) {
                    for (var option : VideoOption.values()) {
                        if (option != BUDGET && !option.isRayTracing()) continue;
                        if (draft.contains(option)) defaults.add(option);
                        else defaults.remove(option);
                    }
                }
                draft = defaults;
                lastProfile = null;
                if (LIGHTING) rtxDraft = RtxOption.selection(true);
                cap = VideoSettings.FPS_LIMIT.defaultValue();
                if (LIGHTING) rtMode = VideoOption.rtModeDefault();
                if (LIGHTING) rtScale = VideoOption.rtScaleDefault();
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
        if (hoveredTooltip != null && !draggingFps && !draggingScroll) {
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
            if (showRtxStats() && cardY < listBottom && cardY + 160 > listTop) rtxMemory = Display.rtxMemory();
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
        String activeRt = LIGHTING && Display.isVulkan() ? formatRtMode(VideoOption.rtModeRequested()) : I18n.getString("options.off");
        drawDiagRow(cardY, 0, tr("active"), backend + " " + Display.getVersion(), TEXT_WHITE);
        drawDiagRow(cardY, 1, tr("device"), Display.getAdapter(), TEXT_WHITE);
        drawDiagRow(cardY, 2, tr("framebuffer"),
                Display.getFramebufferWidth() + " x " + Display.getFramebufferHeight(), TEXT_WHITE);
        drawDiagRow(cardY, 3, tr("presentation"), Display.presenter(), TEXT_WHITE);
        drawDiagRow(cardY, 4, tr("batch"),
                I18n.getString(Display.terrainBatching() ? "options.on" : "options.off"), TEXT_WHITE);
        if (LIGHTING) drawDiagRow(cardY, 5, tr("rt.mode"), activeRt, TEXT_WHITE);
        drawDiagRow(cardY, LIGHTING ? 6 : 5, tr("timing"), frameTiming, TEXT_WHITE);
        if (showRtxStats()) {
            String state = Display.rtxStatus();
            drawDiagRow(cardY, 7, tr("rtx.backend"), state.isEmpty() ? tr("rtx.inactive") : state, TEXT_WHITE);
            drawDiagRow(cardY, 8, tr("rtx.alloc"), rtxMemory, TEXT_WHITE);
            drawDiagRow(cardY, 9, tr("rtx.queue"), Display.rtxQueue(), TEXT_WHITE);
        }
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
