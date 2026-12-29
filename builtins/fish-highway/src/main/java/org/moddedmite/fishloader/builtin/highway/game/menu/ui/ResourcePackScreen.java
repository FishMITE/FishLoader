package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.DynamicTexture;
import net.minecraft.EnumOS;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiScreenTemporaryResourcePackSelect;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.minecraft.PackMetadataSection;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourcePack;
import net.minecraft.ResourcePackRepository;
import net.minecraft.ResourcePackRepositoryEntry;
import net.minecraft.TextureManager;
import net.minecraft.Util;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Minecraft 26.1-style dual-pane Resource Pack selection screen with live search,
 * transferable Available / Selected lists, top-to-bottom priority ordering via
 * icon overlay arrows and double-click, fixed Default/MITE base entry,
 * auto-refreshing pack folder watching, and config/fish-resourcepacks.json persistence.
 */
@SuppressWarnings("unchecked")
public final class ResourcePackScreen extends GuiScreenTemporaryResourcePackSelect implements ScreenHooks.CachedButtons {
    private static final int ID_OPEN_FOLDER = 5;
    private static final int ID_DONE = 6;
    private static final int HEADER_H = 56;
    private static final int FOOTER_H = 33;
    private static final int PANE_TITLE_H = 18;
    private static final int ENTRY_H = 38;
    private static final int PANE_GAP = 16;
    private static final int SCROLLBAR_W = ModernChrome.SCROLLBAR_W;

    private final GuiScreen parent;
    private final GameSettings settings;
    private final ModernChrome chrome = new ModernChrome();
    private ResourcePackRepository repository;
    private ResourceLocation defaultPackIcon;

    // Draft lists: available (unselected) and selected (highest priority at index 0)
    private final List<ResourcePackRepositoryEntry> available = new ArrayList<>();
    private final List<ResourcePackRepositoryEntry> selected = new ArrayList<>();
    private final List<String> initialOrder = new ArrayList<>();
    private ResourcePackRepositoryEntry miteBuiltinEntry;
    private boolean draftInitialized;

    private GuiTextField searchField;
    private String searchQuery = "";
    private GuiButton openFolderButton;
    private GuiButton doneButton;
    private String screenTitle = "Select Resource Packs";
    private String subtitle = "";

    private int paneW;
    private int leftPaneX;
    private int rightPaneX;
    private int paneListTop;
    private int paneListBottom;

    private double leftScrollY;
    private double rightScrollY;
    private int draggingPane; // 0 = none, 1 = left, 2 = right
    private int dragStartMouseY;
    private double dragStartScrollY;

    private int refreshTicks = 20;
    private long lastClickTime;
    private ResourcePackRepositoryEntry lastClickEntry;

    public ResourcePackScreen(GuiScreen parent, GameSettings settings) {
        super(parent, settings);
        this.parent = parent;
        this.settings = settings;
    }

    @Override
    public void removeCachedButton(GuiButton button) {
        if (openFolderButton == button) openFolderButton = null;
        if (doneButton == button) doneButton = null;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        screenTitle = I18n.getString("resourcePack.title");
        subtitle = I18n.getString("resourcePack.folderInfo");
        buttonList.clear();

        repository = mc.getResourcePackRepository();
        repository.updateRepositoryEntriesAll();
        if (!draftInitialized) {
            loadDraftFromRepository();
            draftInitialized = true;
        } else {
            syncDiskEntriesIntoDraft();
        }

        computeLayout();

        String previousText = searchField != null ? searchField.getText() : searchQuery;
        int searchW = Math.min(200, Math.max(120, width - 40));
        searchField = new GuiTextField(fontRenderer, (width - searchW) / 2, 32, searchW, 18);
        searchField.setMaxStringLength(64);
        searchField.setText(previousText);
        searchQuery = previousText;

        int btnY = chrome.footerButtonY();
        openFolderButton = new GuiButton(ID_OPEN_FOLDER, width / 2 - 154, btnY, 150, 20, I18n.getString("resourcePack.openFolder"));
        doneButton = new GuiButton(ID_DONE, width / 2 + 4, btnY, 150, 20, I18n.getString("gui.done"));
        buttonList.add(openFolderButton);
        buttonList.add(doneButton);
        clampScrolls();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    private void computeLayout() {
        chrome.layout(width, height);
        chrome.listTop = HEADER_H;
        chrome.listBottom = Math.max(HEADER_H + 60, height - FOOTER_H);

        paneW = Math.min(200, Math.max(120, (width - 48 - PANE_GAP) / 2));
        int totalW = paneW * 2 + PANE_GAP;
        leftPaneX = (width - totalW) / 2;
        rightPaneX = leftPaneX + paneW + PANE_GAP;
        paneListTop = chrome.listTop + PANE_TITLE_H + 4;
        paneListBottom = chrome.listBottom - 4;
    }

    private void loadDraftFromRepository() {
        available.clear();
        selected.clear();
        initialOrder.clear();
        miteBuiltinEntry = null;

        List<ResourcePackRepositoryEntry> all = new ArrayList<>();
        for (Object obj : repository.getRepositoryEntriesAll()) {
            if (obj instanceof ResourcePackRepositoryEntry entry) {
                if (ResourcePackStore.isBuiltinMitePack(entry.getResourcePackName())) {
                    miteBuiltinEntry = entry;
                } else {
                    all.add(entry);
                }
            }
        }

        // Repository stores low-to-high; right pane displays high-to-low (top = highest priority).
        List<ResourcePackRepositoryEntry> activeLowToHigh = new ArrayList<>();
        for (Object obj : repository.getRepositoryEntries()) {
            if (obj instanceof ResourcePackRepositoryEntry entry && !ResourcePackStore.isBuiltinMitePack(entry.getResourcePackName())) {
                activeLowToHigh.add(entry);
            }
        }
        for (int i = activeLowToHigh.size() - 1; i >= 0; i--) {
            ResourcePackRepositoryEntry entry = activeLowToHigh.get(i);
            selected.add(entry);
            initialOrder.add(entry.getResourcePackName());
        }
        for (ResourcePackRepositoryEntry entry : all) {
            if (!containsByName(selected, entry.getResourcePackName())) {
                available.add(entry);
            }
        }
    }

    private void syncDiskEntriesIntoDraft() {
        if (repository == null) return;
        miteBuiltinEntry = null;
        Map<String, ResourcePackRepositoryEntry> diskByName = new LinkedHashMap<>();
        for (Object obj : repository.getRepositoryEntriesAll()) {
            if (obj instanceof ResourcePackRepositoryEntry entry) {
                if (ResourcePackStore.isBuiltinMitePack(entry.getResourcePackName())) {
                    miteBuiltinEntry = entry;
                } else {
                    diskByName.put(entry.getResourcePackName(), entry);
                }
            }
        }

        List<ResourcePackRepositoryEntry> updatedSelected = new ArrayList<>();
        for (ResourcePackRepositoryEntry entry : selected) {
            ResourcePackRepositoryEntry fresh = diskByName.remove(entry.getResourcePackName());
            if (fresh != null) {
                updatedSelected.add(fresh);
            }
        }
        selected.clear();
        selected.addAll(updatedSelected);

        List<ResourcePackRepositoryEntry> updatedAvailable = new ArrayList<>();
        for (ResourcePackRepositoryEntry entry : available) {
            ResourcePackRepositoryEntry fresh = diskByName.remove(entry.getResourcePackName());
            if (fresh != null) {
                updatedAvailable.add(fresh);
            }
        }
        // Append newly dropped packs to available list
        updatedAvailable.addAll(diskByName.values());
        available.clear();
        available.addAll(updatedAvailable);
        clampScrolls();
    }

    private static boolean containsByName(List<ResourcePackRepositoryEntry> list, String name) {
        for (ResourcePackRepositoryEntry e : list) {
            if (e.getResourcePackName().equals(name)) return true;
        }
        return false;
    }

    private List<ResourcePackRepositoryEntry> filteredAvailable() {
        return filterEntries(available);
    }

    private List<ResourcePackRepositoryEntry> filteredSelected() {
        return filterEntries(selected);
    }

    private List<ResourcePackRepositoryEntry> filterEntries(List<ResourcePackRepositoryEntry> source) {
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return source;
        List<ResourcePackRepositoryEntry> out = new ArrayList<>();
        for (ResourcePackRepositoryEntry entry : source) {
            String name = entry.getResourcePackName();
            String desc = entry.getTexturePackDescription();
            if ((name != null && name.toLowerCase(Locale.ROOT).contains(q))
                    || (desc != null && desc.toLowerCase(Locale.ROOT).contains(q))) {
                out.add(entry);
            }
        }
        return out;
    }

    private int leftContentHeight() {
        return filteredAvailable().size() * ENTRY_H + 6;
    }

    private int fixedSelectedCount() {
        return miteBuiltinEntry != null ? 2 : 1; // MITE pack (if present) + Default
    }

    private int rightContentHeight() {
        return (filteredSelected().size() + fixedSelectedCount()) * ENTRY_H + 6;
    }

    private int maxScroll(int contentH) {
        return Math.max(0, contentH - (paneListBottom - paneListTop));
    }

    private void clampScrolls() {
        leftScrollY = clamp(leftScrollY, 0, maxScroll(leftContentHeight()));
        rightScrollY = clamp(rightScrollY, 0, maxScroll(rightContentHeight()));
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private void selectPack(ResourcePackRepositoryEntry entry) {
        available.remove(entry);
        selected.remove(entry);
        selected.add(0, entry);
        clampScrolls();
    }

    private void unselectPack(ResourcePackRepositoryEntry entry) {
        selected.remove(entry);
        if (!available.contains(entry)) {
            available.add(0, entry);
        }
        clampScrolls();
    }

    private void moveSelected(ResourcePackRepositoryEntry entry, int delta) {
        int idx = selected.indexOf(entry);
        if (idx < 0) return;
        int next = idx + delta;
        if (next < 0 || next >= selected.size()) return;
        Collections.swap(selected, idx, next);
    }

    private void commitAndClose() {
        List<String> currentOrder = new ArrayList<>(selected.size());
        for (ResourcePackRepositoryEntry entry : selected) {
            currentOrder.add(entry.getResourcePackName());
        }
        if (!currentOrder.equals(initialOrder)) {
            // Reverse right-pane high-to-low into repository low-to-high
            List<ResourcePackRepositoryEntry> orderedLowToHigh = new ArrayList<>(selected.size());
            for (int i = selected.size() - 1; i >= 0; i--) {
                orderedLowToHigh.add(selected.get(i));
            }
            var file = ResourcePackStore.configFile(repository).toPath();
            try {
                ResourcePackStore.write(file, currentOrder.reversed());
            } catch (IOException ex) {
                System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Cannot save " + file, ex);
                subtitle = I18n.getString("fish.config.failed") + "  " + file.getFileName();
                return;
            }
            repository.setRepositoryEntries(orderedLowToHigh.toArray(new ResourcePackRepositoryEntry[0]));
            settings.skin = selected.isEmpty() ? "Default" : selected.get(0).getResourcePackName();
            settings.saveOptions();
            mc.refreshResources();
        }
        mc.displayGuiScreen(parent);
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        if (searchField != null) {
            searchField.updateCursorCounter();
        }
        refreshTicks--;
        if (refreshTicks <= 0 && repository != null) {
            repository.updateRepositoryEntriesAll();
            syncDiskEntriesIntoDraft();
            refreshTicks = 20;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == ID_OPEN_FOLDER) {
            openResourcePackFolder();
        } else if (button.id == ID_DONE) {
            commitAndClose();
        }
    }

    private void openResourcePackFolder() {
        if (repository == null) return;
        File dir = repository.getDirResourcepacks();
        String path = dir.getAbsolutePath();
        if (Util.getOSType() == EnumOS.MACOS) {
            try {
                Runtime.getRuntime().exec(new String[]{"/usr/bin/open", path});
                return;
            } catch (IOException ignored) { }
        } else if (Util.getOSType() == EnumOS.WINDOWS) {
            try {
                Runtime.getRuntime().exec(new String[]{"cmd.exe", "/C", "start", "", path});
                return;
            } catch (IOException ignored) { }
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(dir.toURI());
            }
        } catch (Throwable ignored) { }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * width / Math.max(1, mc.displayWidth);
            int mouseY = height - Mouse.getEventY() * height / Math.max(1, mc.displayHeight) - 1;
            if (mouseY >= paneListTop && mouseY < paneListBottom) {
                double delta = -Math.signum(wheel) * 20.0;
                if (mouseX >= leftPaneX && mouseX <= leftPaneX + paneW + SCROLLBAR_W + 4) {
                    leftScrollY += delta;
                    clampScrolls();
                } else if (mouseX >= rightPaneX && mouseX <= rightPaneX + paneW + SCROLLBAR_W + 4) {
                    rightScrollY += delta;
                    clampScrolls();
                }
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (searchField != null) {
            searchField.mouseClicked(mouseX, mouseY, button);
        }
        if (button != 0) return;

        // Check scrollbars first
        if (startPaneScrollbarDrag(1, leftPaneX + paneW + 2, leftContentHeight(), leftScrollY, mouseX, mouseY)) return;
        if (startPaneScrollbarDrag(2, rightPaneX + paneW + 2, rightContentHeight(), rightScrollY, mouseX, mouseY)) return;

        // Footer buttons
        if (openFolderButton != null && openFolderButton.mousePressed(mc, mouseX, mouseY)) {
            mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
            actionPerformed(openFolderButton);
            return;
        }
        if (doneButton != null && doneButton.mousePressed(mc, mouseX, mouseY)) {
            mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
            actionPerformed(doneButton);
            return;
        }

        // Dual pane card interactions
        if (mouseY >= paneListTop && mouseY < paneListBottom) {
            if (mouseX >= leftPaneX && mouseX < leftPaneX + paneW) {
                handleLeftPaneClick(mouseX, mouseY);
            } else if (mouseX >= rightPaneX && mouseX < rightPaneX + paneW) {
                handleRightPaneClick(mouseX, mouseY);
            }
        }
    }

    private boolean startPaneScrollbarDrag(int paneId, int barX, int contentH, double currentScroll, int mouseX, int mouseY) {
        if (maxScroll(contentH) <= 0) return false;
        if (mouseX >= barX - 2 && mouseX <= barX + SCROLLBAR_W + 2 && mouseY >= paneListTop && mouseY <= paneListBottom) {
            draggingPane = paneId;
            dragStartMouseY = mouseY;
            dragStartScrollY = currentScroll;
            return true;
        }
        return false;
    }

    private void handleLeftPaneClick(int mouseX, int mouseY) {
        List<ResourcePackRepositoryEntry> list = filteredAvailable();
        int relY = mouseY - paneListTop + (int) Math.round(leftScrollY);
        if (relY < 0) return;
        int idx = relY / ENTRY_H;
        if (idx < 0 || idx >= list.size()) return;

        ResourcePackRepositoryEntry entry = list.get(idx);
        int rowY = paneListTop + idx * ENTRY_H - (int) Math.round(leftScrollY);
        int iconX = leftPaneX + 3;
        int iconY = rowY + 3;

        boolean clickedIcon = mouseX >= iconX && mouseX < iconX + 32 && mouseY >= iconY && mouseY < iconY + 32;
        long now = System.currentTimeMillis();
        boolean doubleClick = (entry == lastClickEntry && now - lastClickTime < 350L);
        lastClickEntry = entry;
        lastClickTime = now;

        if (clickedIcon || doubleClick) {
            mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
            selectPack(entry);
            lastClickEntry = null;
        }
    }

    private void handleRightPaneClick(int mouseX, int mouseY) {
        List<ResourcePackRepositoryEntry> list = filteredSelected();
        int relY = mouseY - paneListTop + (int) Math.round(rightScrollY);
        if (relY < 0) return;
        int idx = relY / ENTRY_H;
        if (idx < 0 || idx >= list.size()) return; // Default entry at list.size() is fixed

        ResourcePackRepositoryEntry entry = list.get(idx);
        int realIndex = selected.indexOf(entry);
        int rowY = paneListTop + idx * ENTRY_H - (int) Math.round(rightScrollY);
        int iconX = rightPaneX + 3;
        int iconY = rowY + 3;

        if (mouseX >= iconX && mouseX < iconX + 32 && mouseY >= iconY && mouseY < iconY + 32) {
            int localX = mouseX - iconX;
            int localY = mouseY - iconY;
            if (localX < 16) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                unselectPack(entry);
                lastClickEntry = null;
                return;
            }
            if (localY < 16 && realIndex > 0) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                moveSelected(entry, -1);
                lastClickEntry = null;
                return;
            }
            if (localY >= 16 && realIndex >= 0 && realIndex < selected.size() - 1) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                moveSelected(entry, 1);
                lastClickEntry = null;
                return;
            }
            return;
        }

        long now = System.currentTimeMillis();
        boolean doubleClick = (entry == lastClickEntry && now - lastClickTime < 350L);
        lastClickEntry = entry;
        lastClickTime = now;
        if (doubleClick) {
            mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
            unselectPack(entry);
            lastClickEntry = null;
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (draggingPane != 0) {
            int contentH = draggingPane == 1 ? leftContentHeight() : rightContentHeight();
            int max = maxScroll(contentH);
            if (max > 0) {
                int viewH = paneListBottom - paneListTop;
                int thumbH = Math.max(24, (int) ((long) viewH * viewH / Math.max(1, contentH)));
                int trackH = Math.max(1, viewH - thumbH);
                double updated = dragStartScrollY + (double) (mouseY - dragStartMouseY) * max / trackH;
                if (draggingPane == 1) {
                    leftScrollY = clamp(updated, 0, max);
                } else {
                    rightScrollY = clamp(updated, 0, max);
                }
            }
            return;
        }
        super.mouseClickMove(mouseX, mouseY, button, time);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (button == 0) draggingPane = 0;
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (searchField != null && searchField.isFocused()) {
            if (code == Keyboard.KEY_ESCAPE) {
                if (!searchQuery.isEmpty()) {
                    searchField.setText("");
                    searchQuery = "";
                    clampScrolls();
                } else {
                    searchField.setFocused(false);
                }
                return;
            }
            if (searchField.textboxKeyTyped(key, code)) {
                searchQuery = searchField.getText();
                clampScrolls();
                return;
            }
        }
        if (code == Keyboard.KEY_ESCAPE) {
            // Esc cancels unsaved draft changes without reloading resources
            mc.displayGuiScreen(parent);
            return;
        }
        super.keyTyped(key, code);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        computeLayout();
        chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);

        // Column headers
        String availTitle = OptionsScreen.tr("fish.options.pack.available", "Available");
        String selTitle = OptionsScreen.tr("fish.options.pack.selected", "Selected");
        drawPaneHeader(leftPaneX, availTitle);
        drawPaneHeader(rightPaneX, selTitle);

        String hoveredTooltip = null;
        hoveredTooltip = drawAvailablePane(mouseX, mouseY, hoveredTooltip);
        hoveredTooltip = drawSelectedPane(mouseX, mouseY, hoveredTooltip);

        drawPaneScrollbar(1, leftPaneX + paneW + 2, leftContentHeight(), leftScrollY, mouseX, mouseY);
        drawPaneScrollbar(2, rightPaneX + paneW + 2, rightContentHeight(), rightScrollY, mouseX, mouseY);

        chrome.drawHeaderAndFooterChrome();
        drawCenteredString(fontRenderer, screenTitle, width / 2, 8, ModernChrome.TEXT_WHITE);
        drawCenteredString(fontRenderer, ModernChrome.fit(fontRenderer, subtitle, width - 20), width / 2, 19, ModernChrome.TEXT_MUTED);

        if (searchField != null) {
            searchField.drawTextBox();
            if (searchQuery.isEmpty() && !searchField.isFocused()) {
                String placeholder = OptionsScreen.tr("fish.options.pack.search", "Search...");
                int searchW = Math.min(200, Math.max(120, width - 40));
                drawString(fontRenderer, placeholder, (width - searchW) / 2 + 5, 37, 0x808080);
            }
        }

        int btnY = chrome.footerButtonY();
        if (openFolderButton != null) {
            openFolderButton.xPosition = width / 2 - 154;
            openFolderButton.yPosition = btnY;
            openFolderButton.drawButton(mc, mouseX, mouseY);
        }
        if (doneButton != null) {
            doneButton.xPosition = width / 2 + 4;
            doneButton.yPosition = btnY;
            doneButton.drawButton(mc, mouseX, mouseY);
        }

        if (hoveredTooltip != null && draggingPane == 0) {
            chrome.drawTooltip(fontRenderer, hoveredTooltip, mouseX, mouseY);
        }
    }

    private void drawPaneHeader(int paneX, String title) {
        int y = chrome.listTop + 5;
        drawCenteredString(fontRenderer, title, paneX + paneW / 2, y, ModernChrome.TEXT_WHITE);
        int textW = fontRenderer.getStringWidth(title);
        int cx = paneX + paneW / 2;
        drawRect(cx - textW / 2, y + 10, cx + textW / 2, y + 11, 0x88ffffff);
    }

    private String drawAvailablePane(int mouseX, int mouseY, String hoveredTooltip) {
        List<ResourcePackRepositoryEntry> list = filteredAvailable();
        int scroll = (int) Math.round(leftScrollY);
        boolean inPane = mouseX >= leftPaneX && mouseX < leftPaneX + paneW && mouseY >= paneListTop && mouseY < paneListBottom;

        drawRect(leftPaneX, paneListTop, leftPaneX + paneW, paneListBottom, 0x44000000);
        chrome.beginScissor(leftPaneX, paneListTop, paneW, paneListBottom - paneListTop);
        for (int i = 0; i < list.size(); i++) {
            int rowY = paneListTop + i * ENTRY_H - scroll;
            if (rowY + ENTRY_H < paneListTop || rowY > paneListBottom) continue;

            ResourcePackRepositoryEntry entry = list.get(i);
            boolean hovered = inPane && mouseY >= rowY && mouseY < rowY + ENTRY_H - 2;
            drawPackCard(leftPaneX, rowY, entry, false, hovered, false, false, false, mouseX, mouseY);
            if (hovered) {
                hoveredTooltip = buildTooltip(entry.getResourcePackName(), entry.getTexturePackDescription());
            }
        }
        if (list.isEmpty()) {
            String empty = OptionsScreen.tr("fish.options.pack.empty", "No available packs");
            drawCenteredString(fontRenderer, empty, leftPaneX + paneW / 2, paneListTop + 14, ModernChrome.TEXT_MUTED);
        }
        chrome.endScissor();
        return hoveredTooltip;
    }

    private String drawSelectedPane(int mouseX, int mouseY, String hoveredTooltip) {
        List<ResourcePackRepositoryEntry> list = filteredSelected();
        int scroll = (int) Math.round(rightScrollY);
        boolean inPane = mouseX >= rightPaneX && mouseX < rightPaneX + paneW && mouseY >= paneListTop && mouseY < paneListBottom;

        drawRect(rightPaneX, paneListTop, rightPaneX + paneW, paneListBottom, 0x44000000);
        chrome.beginScissor(rightPaneX, paneListTop, paneW, paneListBottom - paneListTop);
        int userCount = list.size();
        int miteIndex = miteBuiltinEntry != null ? userCount : -1;
        int defaultIndex = userCount + (miteBuiltinEntry != null ? 1 : 0);
        int total = defaultIndex + 1;
        for (int i = 0; i < total; i++) {
            int rowY = paneListTop + i * ENTRY_H - scroll;
            if (rowY + ENTRY_H < paneListTop || rowY > paneListBottom) continue;

            boolean hovered = inPane && mouseY >= rowY && mouseY < rowY + ENTRY_H - 2;
            if (i == miteIndex && miteBuiltinEntry != null) {
                drawBuiltinEntryCard(rightPaneX, rowY, miteBuiltinEntry, hovered);
                if (hovered) {
                    hoveredTooltip = buildTooltip(miteBuiltinEntry.getResourcePackName(), miteBuiltinEntry.getTexturePackDescription());
                }
            } else if (i == defaultIndex) {
                drawDefaultCard(rightPaneX, rowY, hovered);
                if (hovered) {
                    hoveredTooltip = OptionsScreen.tr("fish.options.pack.default.tip", "Base Minecraft and MITE resources (fixed at bottom).");
                }
            } else {
                ResourcePackRepositoryEntry entry = list.get(i);
                int realIdx = selected.indexOf(entry);
                boolean canUp = realIdx > 0;
                boolean canDown = realIdx >= 0 && realIdx < selected.size() - 1;
                drawPackCard(rightPaneX, rowY, entry, true, hovered, true, canUp, canDown, mouseX, mouseY);
                if (hovered) {
                    hoveredTooltip = buildTooltip(entry.getResourcePackName(), entry.getTexturePackDescription());
                }
            }
        }
        chrome.endScissor();
        return hoveredTooltip;
    }

    private void drawPackCard(int x, int rowY, ResourcePackRepositoryEntry entry, boolean isSelectedPane,
                              boolean hovered, boolean canRemove, boolean canUp, boolean canDown, int mouseX, int mouseY) {
        int cardH = ENTRY_H - 2;
        if (hovered) {
            chrome.drawRowHighlight(x, rowY, paneW, cardH, false);
        } else {
            drawRect(x, rowY, x + paneW, rowY + cardH, isSelectedPane ? 0x66000000 : 0x33000000);
        }

        int iconX = x + 3;
        int iconY = rowY + 2;
        entry.bindTexturePackIcon(mc.getTextureManager());
        ModernChrome.drawIconQuad(iconX, iconY, 32, 32);

        if (hovered) {
            drawRect(iconX, iconY, iconX + 32, iconY + 32, 0xa0000000);
            boolean inIcon = mouseX >= iconX && mouseX < iconX + 32 && mouseY >= iconY && mouseY < iconY + 32;
            if (!isSelectedPane) {
                int color = inIcon ? 0xffffa0 : 0xffe0e0e0;
                drawRightArrow(iconX + 12, iconY + 10, 6, color);
            } else {
                int localX = mouseX - iconX;
                int localY = mouseY - iconY;
                if (canRemove) {
                    int leftColor = (inIcon && localX < 16) ? 0xffffa0 : 0xffe0e0e0;
                    drawLeftArrow(iconX + 10, iconY + 10, 6, leftColor);
                }
                if (canUp) {
                    int upColor = (inIcon && localX >= 16 && localY < 16) ? 0xffffa0 : 0xffe0e0e0;
                    drawUpArrow(iconX + 24, iconY + 5, 5, upColor);
                }
                if (canDown) {
                    int downColor = (inIcon && localX >= 16 && localY >= 16) ? 0xffffa0 : 0xffe0e0e0;
                    drawDownArrow(iconX + 24, iconY + 26, 5, downColor);
                }
            }
        }

        int textX = iconX + 36;
        int maxTextW = paneW - 42;
        drawString(fontRenderer, ModernChrome.fit(fontRenderer, entry.getResourcePackName(), maxTextW), textX, rowY + 4, ModernChrome.TEXT_WHITE);
        String desc = entry.getTexturePackDescription();
        if (desc != null && !desc.isEmpty()) {
            List<String> lines = fontRenderer.listFormattedStringToWidth(desc, maxTextW);
            for (int l = 0; l < Math.min(2, lines.size()); l++) {
                drawString(fontRenderer, lines.get(l), textX, rowY + 15 + l * 10, ModernChrome.TEXT_MUTED);
            }
        }
    }

    private void drawBuiltinEntryCard(int x, int rowY, ResourcePackRepositoryEntry entry, boolean hovered) {
        int cardH = ENTRY_H - 2;
        drawRect(x, rowY, x + paneW, rowY + cardH, hovered ? 0x77000000 : 0x55000000);
        drawFrame(x, rowY, paneW, cardH, 0x55ffffff);

        int iconX = x + 3;
        int iconY = rowY + 2;
        entry.bindTexturePackIcon(mc.getTextureManager());
        ModernChrome.drawIconQuad(iconX, iconY, 32, 32);

        int textX = iconX + 36;
        String badge = OptionsScreen.tr("fish.options.pack.builtin", "Built-in");
        int badgeW = fontRenderer.getStringWidth(badge);
        drawString(fontRenderer, badge, x + paneW - badgeW - 5, rowY + 4, 0x80c8ff);

        int maxNameW = Math.max(20, paneW - 44 - badgeW - 6);
        drawString(fontRenderer, ModernChrome.fit(fontRenderer, entry.getResourcePackName(), maxNameW), textX, rowY + 4, ModernChrome.TEXT_WHITE);
        String desc = entry.getTexturePackDescription();
        if (desc != null && !desc.isEmpty()) {
            List<String> lines = fontRenderer.listFormattedStringToWidth(desc, paneW - 42);
            for (int l = 0; l < Math.min(2, lines.size()); l++) {
                drawString(fontRenderer, lines.get(l), textX, rowY + 15 + l * 10, ModernChrome.TEXT_MUTED);
            }
        }
    }

    private void drawDefaultCard(int x, int rowY, boolean hovered) {
        int cardH = ENTRY_H - 2;
        drawRect(x, rowY, x + paneW, rowY + cardH, hovered ? 0x77000000 : 0x55000000);
        drawFrame(x, rowY, paneW, cardH, 0x55ffffff);

        int iconX = x + 3;
        int iconY = rowY + 2;
        String description = OptionsScreen.tr("fish.options.pack.default.desc", "The default look of Minecraft & MITE");
        TextureManager textures = mc.getTextureManager();
        if (repository != null) {
            ResourcePack defaultPack = repository.rprDefaultResourcePack;
            try {
                PackMetadataSection meta = (PackMetadataSection) defaultPack.getPackMetadata(repository.rprMetadataSerializer, "pack");
                if (meta != null && meta.getPackDescription() != null && !meta.getPackDescription().isEmpty()) {
                    description = meta.getPackDescription();
                }
                if (defaultPackIcon == null) {
                    defaultPackIcon = textures.getDynamicTextureLocation("texturepackicon", new DynamicTexture(defaultPack.getPackImage()));
                }
            } catch (Exception ignored) { }
        }
        if (defaultPackIcon != null) {
            textures.bindTexture(defaultPackIcon);
            ModernChrome.drawIconQuad(iconX, iconY, 32, 32);
        }

        int textX = iconX + 36;
        String badge = OptionsScreen.tr("fish.options.pack.builtin", "Built-in");
        int badgeW = fontRenderer.getStringWidth(badge);
        drawString(fontRenderer, badge, x + paneW - badgeW - 5, rowY + 4, 0x80c8ff);

        int maxNameW = Math.max(20, paneW - 44 - badgeW - 6);
        drawString(fontRenderer, ModernChrome.fit(fontRenderer, "Default", maxNameW), textX, rowY + 4, ModernChrome.TEXT_WHITE);
        List<String> lines = fontRenderer.listFormattedStringToWidth(description, paneW - 42);
        for (int l = 0; l < Math.min(2, lines.size()); l++) {
            drawString(fontRenderer, lines.get(l), textX, rowY + 15 + l * 10, ModernChrome.TEXT_MUTED);
        }
    }

    private void drawPaneScrollbar(int paneId, int barX, int contentH, double scroll, int mouseX, int mouseY) {
        int max = maxScroll(contentH);
        if (max <= 0) return;
        int viewH = paneListBottom - paneListTop;
        int thumbH = Math.max(24, (int) ((long) viewH * viewH / Math.max(1, contentH)));
        int trackH = Math.max(1, viewH - thumbH);
        int thumbY = paneListTop + (int) Math.round(scroll / max * trackH);
        boolean hover = draggingPane == paneId || (mouseX >= barX - 2 && mouseX <= barX + SCROLLBAR_W + 2
                && mouseY >= thumbY && mouseY <= thumbY + thumbH);

        drawRect(barX, paneListTop, barX + SCROLLBAR_W, paneListBottom, 0x80000000);
        drawRect(barX, thumbY, barX + SCROLLBAR_W, thumbY + thumbH, hover ? 0xffa8a8a8 : 0xff808080);
        drawRect(barX, thumbY, barX + SCROLLBAR_W - 1, thumbY + thumbH - 1, hover ? 0xffdcdcdc : 0xffc0c0c0);
    }

    private void drawFrame(int x, int y, int w, int h, int color) {
        drawRect(x, y, x + w, y + 1, color);
        drawRect(x, y + h - 1, x + w, y + h, color);
        drawRect(x, y, x + 1, y + h, color);
        drawRect(x + w - 1, y, x + w, y + h, color);
    }

    private void drawRightArrow(int x, int y, int size, int color) {
        for (int i = 0; i < size; i++) {
            drawRect(x + i, y + i, x + i + 1, y + size * 2 - 1 - i, color);
        }
    }

    private void drawLeftArrow(int x, int y, int size, int color) {
        for (int i = 0; i < size; i++) {
            drawRect(x - i, y + i, x - i + 1, y + size * 2 - 1 - i, color);
        }
    }

    private void drawUpArrow(int cx, int topY, int size, int color) {
        for (int i = 0; i < size; i++) {
            drawRect(cx - i, topY + i, cx + i + 1, topY + i + 1, color);
        }
    }

    private void drawDownArrow(int cx, int bottomY, int size, int color) {
        for (int i = 0; i < size; i++) {
            drawRect(cx - i, bottomY - i - 1, cx + i + 1, bottomY - i, color);
        }
    }

    private static String buildTooltip(String name, String description) {
        if (description == null || description.isEmpty()) return name;
        return name + "\n" + description;
    }
}
