package org.moddedmite.fishloader.builtin.menu.game.ui;

import net.minecraft.EnumChatFormatting;
import net.minecraft.EnumGameType;
import net.minecraft.GuiButton;
import net.minecraft.GuiErrorScreen;
import net.minecraft.GuiScreen;
import net.minecraft.GuiSelectWorld;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.minecraft.ISaveFormat;
import net.minecraft.ISaveHandler;
import net.minecraft.MathHelper;
import net.minecraft.Minecraft;
import net.minecraft.SaveFormatComparator;
import net.minecraft.StatList;
import net.minecraft.ThreadedFileIOBase;
import net.minecraft.WorldInfo;
import org.lwjgl.input.Keyboard;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Minecraft 26.1-style Singleplayer world selection screen with synchronized
 * title-screen panorama, live search bar, modern world cards with hover play
 * overlay, MITE validation badges, keyboard navigation, and modern sub-screens
 * for Create, Edit/Rename, Re-Create, and Delete.
 */
@SuppressWarnings("unchecked")
public final class SelectWorldScreen extends GuiSelectWorld {
    private static final int HEADER_H = 52;
    private static final int FOOTER_H = 64;
    private static final int LIST_W = 280;
    private static final int ROW_H = 36;

    private static final int ID_PLAY = 1;
    private static final int ID_CREATE = 3;
    private static final int ID_EDIT = 6;
    private static final int ID_DELETE = 2;
    private static final int ID_RECREATE = 7;
    private static final int ID_CANCEL = 0;

    private final DateFormat dateFormatter = new SimpleDateFormat();
    private final GuiScreen parent;
    private final ModernChrome chrome = new ModernChrome();

    private List<SaveFormatComparator> allSaves = Collections.emptyList();
    private final List<SaveFormatComparator> filteredSaves = new ArrayList<>();
    private String selectedFileName;
    private boolean launching;

    private GuiTextField searchField;
    private String searchQuery = "";
    private int searchX;
    private int searchY;
    private int searchW;

    private GuiButton playButton;
    private GuiButton createButton;
    private GuiButton editButton;
    private GuiButton deleteButton;
    private GuiButton recreateButton;
    private GuiButton cancelButton;

    private String localizedWorldText = "World";
    private String localizedMustConvertText = "Must be converted!";
    private final String[] localizedGameModeText = new String[3];

    private long lastClickTime;
    private int lastClickIndex = -1;

    public SelectWorldScreen(GuiScreen parent) {
        super(parent);
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        screenTitle = I18n.getString("selectWorld.title");
        localizedWorldText = I18n.getString("selectWorld.world");
        localizedMustConvertText = I18n.getString("selectWorld.conversion");
        localizedGameModeText[EnumGameType.SURVIVAL.getID()] = I18n.getString("gameMode.survival");
        localizedGameModeText[EnumGameType.CREATIVE.getID()] = I18n.getString("gameMode.creative");
        localizedGameModeText[EnumGameType.ADVENTURE.getID()] = I18n.getString("gameMode.adventure");

        launching = false;
        buttonList.clear();

        if (!reloadSaves()) {
            return;
        }

        layoutChrome();

        searchW = 200;
        searchX = (width - searchW) / 2;
        searchY = 26;
        searchField = new GuiTextField(fontRenderer, searchX, searchY, searchW, 18);
        searchField.setMaxStringLength(64);
        searchField.setText(searchQuery);
        searchField.setFocused(false);

        // 2-row MC 26.1 footer bar (308px total width)
        int row1Y = chrome.listBottom + 8;
        int row2Y = row1Y + 24;
        int left = width / 2 - 154;

        playButton = new GuiButton(ID_PLAY, left, row1Y, 150, 20, I18n.getString("selectWorld.select"));
        createButton = new GuiButton(ID_CREATE, left + 158, row1Y, 150, 20, I18n.getString("selectWorld.create"));

        editButton = new GuiButton(ID_EDIT, left, row2Y, 72, 20, I18n.getString("selectWorld.rename"));
        deleteButton = new GuiButton(ID_DELETE, left + 76, row2Y, 72, 20, I18n.getString("selectWorld.delete"));
        recreateButton = new GuiButton(ID_RECREATE, left + 158, row2Y, 72, 20, I18n.getString("selectWorld.recreate"));
        cancelButton = new GuiButton(ID_CANCEL, left + 236, row2Y, 72, 20, I18n.getString("gui.cancel"));

        buttonList.add(playButton);
        buttonList.add(createButton);
        buttonList.add(editButton);
        buttonList.add(deleteButton);
        buttonList.add(recreateButton);
        buttonList.add(cancelButton);

        applyFilter();
        updateButtonStates();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        if (searchField != null) {
            searchField.updateCursorCounter();
        }
    }

    private void layoutChrome() {
        chrome.width = width;
        chrome.height = height;
        chrome.left = (width - LIST_W) / 2;
        chrome.listTop = HEADER_H;
        chrome.listBottom = Math.max(HEADER_H + 40, height - FOOTER_H);
        recomputeContentHeight();
    }

    private void recomputeContentHeight() {
        chrome.contentHeight = 8 + filteredSaves.size() * ROW_H + 8;
        chrome.clampScroll();
    }

    private boolean reloadSaves() {
        try {
            ISaveFormat saveLoader = mc.getSaveLoader();
            List<SaveFormatComparator> loaded = new ArrayList<SaveFormatComparator>(saveLoader.getSaveList());
            Collections.sort(loaded);
            allSaves = loaded;
            return true;
        } catch (Exception ex) {
            ex.printStackTrace();
            mc.displayGuiScreen(new GuiErrorScreen("Unable to load worlds", ex.getMessage()));
            return false;
        }
    }

    private void applyFilter() {
        filteredSaves.clear();
        String query = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        for (SaveFormatComparator save : allSaves) {
            if (query.isEmpty()) {
                filteredSaves.add(save);
                continue;
            }
            String display = save.getDisplayName() == null ? "" : save.getDisplayName().toLowerCase(Locale.ROOT);
            String file = save.getFileName() == null ? "" : save.getFileName().toLowerCase(Locale.ROOT);
            if (display.contains(query) || file.contains(query)) {
                filteredSaves.add(save);
            }
        }

        if (selectedFileName != null && getSelectedIndex() < 0) {
            selectedFileName = null;
        }
        recomputeContentHeight();
        updateButtonStates();
    }

    private int getSelectedIndex() {
        if (selectedFileName == null) return -1;
        for (int i = 0; i < filteredSaves.size(); i++) {
            if (selectedFileName.equals(filteredSaves.get(i).getFileName())) {
                return i;
            }
        }
        return -1;
    }

    private SaveFormatComparator getSelectedSave() {
        int idx = getSelectedIndex();
        return idx >= 0 ? filteredSaves.get(idx) : null;
    }

    private String resolveDisplayName(SaveFormatComparator save, int index) {
        String name = save.getDisplayName();
        if (name == null || MathHelper.stringNullOrLengthZero(name)) {
            return localizedWorldText + " " + (index + 1);
        }
        return name;
    }

    private void updateButtonStates() {
        SaveFormatComparator selected = getSelectedSave();
        boolean hasSelection = selected != null;
        boolean valid = hasSelection && selected.passed_validation;

        if (playButton != null) playButton.enabled = valid;
        if (editButton != null) editButton.enabled = valid;
        if (deleteButton != null) deleteButton.enabled = hasSelection;
        if (recreateButton != null) recreateButton.enabled = valid;
    }

    private void selectIndex(int index) {
        if (index < 0 || index >= filteredSaves.size()) {
            selectedFileName = null;
        } else {
            selectedFileName = filteredSaves.get(index).getFileName();
            ensureVisible(index);
        }
        updateButtonStates();
    }

    private void ensureVisible(int index) {
        int rowTop = 8 + index * ROW_H;
        int rowBottom = rowTop + ROW_H;
        int viewH = chrome.listBottom - chrome.listTop;
        if (rowTop < chrome.scrollY) {
            chrome.scrollY = rowTop - 4;
        } else if (rowBottom > chrome.scrollY + viewH) {
            chrome.scrollY = rowBottom - viewH + 4;
        }
        chrome.clampScroll();
    }

    private void playWorld(SaveFormatComparator save, int index) {
        if (save == null || !save.passed_validation || launching) return;
        String fileName = save.getFileName();
        if (fileName == null) {
            fileName = "World" + index;
        }
        String displayName = resolveDisplayName(save, index);

        launching = true;
        if (mc.getSaveLoader().canLoadWorld(fileName)) {
            while (!ThreadedFileIOBase.isFinished()) {
                try {
                    Thread.sleep(500L);
                } catch (InterruptedException ignored) {
                }
            }
            mc.displayGuiScreen(null);
            mc.launchIntegratedServer(fileName, displayName, null);
            mc.statFileWriter.readStat(StatList.loadWorldStat, 1);
            mc.increment_loadWorldStat_asap = true;
        } else {
            launching = false;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;

        switch (button.id) {
            case ID_CANCEL:
                mc.displayGuiScreen(parent);
                return;
            case ID_CREATE:
                mc.displayGuiScreen(new CreateWorldScreen(this));
                return;
            case ID_PLAY: {
                int idx = getSelectedIndex();
                if (idx >= 0) {
                    playWorld(filteredSaves.get(idx), idx);
                }
                return;
            }
            case ID_EDIT: {
                SaveFormatComparator save = getSelectedSave();
                if (save != null && save.passed_validation) {
                    mc.displayGuiScreen(new EditWorldScreen(this, save.getFileName()));
                }
                return;
            }
            case ID_DELETE: {
                int idx = getSelectedIndex();
                if (idx >= 0) {
                    SaveFormatComparator save = filteredSaves.get(idx);
                    String name = resolveDisplayName(save, idx);
                    mc.displayGuiScreen(new ConfirmDeleteWorldScreen(this, name, save.getFileName()));
                }
                return;
            }
            case ID_RECREATE: {
                SaveFormatComparator save = getSelectedSave();
                if (save != null && save.passed_validation) {
                    CreateWorldScreen createScreen = new CreateWorldScreen(this);
                    ISaveHandler handler = mc.getSaveLoader().getSaveLoader(save.getFileName(), false);
                    WorldInfo info = handler.loadWorldInfo();
                    handler.flush();
                    if (info != null) {
                        createScreen.func_82286_a(info);
                    }
                    mc.displayGuiScreen(createScreen);
                }
                return;
            }
            default:
                break;
        }
    }

    void deleteConfirmed(String fileName) {
        if (fileName != null) {
            ISaveFormat saveLoader = mc.getSaveLoader();
            saveLoader.flushCache();
            saveLoader.deleteWorldDirectory(fileName);
            if (fileName.equals(selectedFileName)) {
                selectedFileName = null;
            }
            if (!reloadSaves()) {
                return;
            }
            applyFilter();
        }
        mc.displayGuiScreen(this);
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
        if (searchField != null && searchField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = "";
                    searchField.setText("");
                    applyFilter();
                } else {
                    searchField.setFocused(false);
                }
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                searchField.setFocused(false);
                return;
            }
            if (searchField.textboxKeyTyped(c, keyCode)) {
                searchQuery = searchField.getText();
                applyFilter();
                return;
            }
        }

        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (selectedFileName != null) {
                selectedFileName = null;
                updateButtonStates();
            } else {
                mc.displayGuiScreen(parent);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            int idx = getSelectedIndex();
            if (idx >= 0) {
                playWorld(filteredSaves.get(idx), idx);
            } else {
                mc.displayGuiScreen(new CreateWorldScreen(this));
            }
            return;
        }
        if (keyCode == Keyboard.KEY_DELETE) {
            if (deleteButton != null && deleteButton.enabled) {
                actionPerformed(deleteButton);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_UP) {
            if (!filteredSaves.isEmpty()) {
                int idx = getSelectedIndex();
                selectIndex(idx <= 0 ? 0 : idx - 1);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_DOWN) {
            if (!filteredSaves.isEmpty()) {
                int idx = getSelectedIndex();
                selectIndex(idx < 0 ? 0 : Math.min(filteredSaves.size() - 1, idx + 1));
            }
            return;
        }
        chrome.handleScrollKeys(keyCode);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        chrome.handleMouseWheel();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && searchField != null) {
            // Clear search "x" button inside search box
            if (!searchQuery.isEmpty()
                    && mouseX >= searchX + searchW - 16 && mouseX <= searchX + searchW
                    && mouseY >= searchY && mouseY <= searchY + 18) {
                searchQuery = "";
                searchField.setText("");
                searchField.setFocused(true);
                applyFilter();
                return;
            }
            searchField.mouseClicked(mouseX, mouseY, button);
            if (mouseX >= searchX && mouseX <= searchX + searchW
                    && mouseY >= searchY && mouseY <= searchY + 18) {
                return;
            }
        }

        if (chrome.startScrollbarDrag(mouseX, mouseY, button, LIST_W)) {
            return;
        }

        if (button == 0 && chrome.isMouseInList(mouseY)
                && mouseX >= chrome.left && mouseX <= chrome.left + LIST_W) {
            int rowIdx = hitTestRow(mouseY);
            if (rowIdx >= 0 && rowIdx < filteredSaves.size()) {
                SaveFormatComparator save = filteredSaves.get(rowIdx);
                long now = Minecraft.getSystemTime();
                boolean doubleClick = rowIdx == lastClickIndex && (now - lastClickTime) < 250L;
                lastClickIndex = rowIdx;
                lastClickTime = now;
                selectIndex(rowIdx);
                if (doubleClick && save.passed_validation) {
                    playWorld(save, rowIdx);
                }
                return;
            }
        }

        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (chrome.dragScrollbar(mouseY)) {
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        if (which >= 0) {
            chrome.releaseScrollbar();
        }
        super.mouseMovedOrUp(mouseX, mouseY, which);
    }

    private int hitTestRow(int mouseY) {
        int contentY = mouseY - chrome.listTop + (int) Math.round(chrome.scrollY) - 8;
        if (contentY < 0) return -1;
        return contentY / ROW_H;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        Minecraft.clearWorldSessionClientData();

        chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);
        chrome.drawHeaderAndFooterChrome();

        // Title & Search bar
        drawCenteredString(fontRenderer, screenTitle, width / 2, 10, ModernChrome.TEXT_WHITE);
        if (searchField != null) {
            searchField.drawTextBox();
            if (searchQuery.isEmpty() && !searchField.isFocused()) {
                drawString(fontRenderer, I18n.getString("fish.options.pack.search"),
                        searchX + 5, searchY + 5, 0x808080);
            } else if (!searchQuery.isEmpty()) {
                boolean clearHover = mouseX >= searchX + searchW - 16 && mouseX <= searchX + searchW
                        && mouseY >= searchY && mouseY <= searchY + 18;
                drawCenteredString(fontRenderer, "x", searchX + searchW - 8, searchY + 5,
                        clearHover ? ModernChrome.TEXT_WHITE : ModernChrome.TEXT_MUTED);
            }
        }

        String hoveredTooltip = null;
        int selectedIdx = getSelectedIndex();

        chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);

        if (filteredSaves.isEmpty()) {
            String emptyMsg = allSaves.isEmpty()
                    ? I18n.getString("fish.singleplayer.empty")
                    : I18n.getString("fish.singleplayer.no_match");
            drawCenteredString(fontRenderer, emptyMsg, width / 2,
                    chrome.listTop + (chrome.listBottom - chrome.listTop) / 2 - 4,
                    ModernChrome.TEXT_MUTED);
        } else {
            int y = chrome.listTop + 8 - (int) Math.round(chrome.scrollY);
            for (int i = 0; i < filteredSaves.size(); i++) {
                SaveFormatComparator save = filteredSaves.get(i);
                int rowTop = y + i * ROW_H;
                int rowBottom = rowTop + ROW_H - 2;
                if (rowBottom >= chrome.listTop && rowTop <= chrome.listBottom) {
                    String tip = drawWorldCard(save, i, chrome.left, rowTop, i == selectedIdx, mouseX, mouseY);
                    if (tip != null) {
                        hoveredTooltip = tip;
                    }
                }
            }
        }

        chrome.endScissor();
        chrome.drawScrollbar(mouseX, mouseY, LIST_W);

        // Footer buttons
        for (Object obj : buttonList) {
            ((GuiButton) obj).drawButton(mc, mouseX, mouseY);
        }

        if (hoveredTooltip != null) {
            chrome.drawTooltip(fontRenderer, hoveredTooltip, mouseX, mouseY);
        }
    }

    private String drawWorldCard(SaveFormatComparator save, int index, int x, int y,
                                 boolean selected, int mouseX, int mouseY) {
        int cardH = ROW_H - 2;
        boolean hovered = chrome.isMouseInList(mouseY)
                && mouseX >= x && mouseX < x + LIST_W
                && mouseY >= y && mouseY < y + cardH;

        if (selected) {
            drawRect(x, y, x + LIST_W, y + cardH, 0x70000000);
            drawRect(x, y, x + LIST_W, y + 1, 0xffffffff);
            drawRect(x, y + cardH - 1, x + LIST_W, y + cardH, 0xffffffff);
            drawRect(x, y, x + 1, y + cardH, 0xffffffff);
            drawRect(x + LIST_W - 1, y, x + LIST_W, y + cardH, 0xffffffff);
        } else if (hovered) {
            drawRect(x, y, x + LIST_W, y + cardH, 0x38ffffff);
        }

        int textX = x + 6;
        int maxTextW = LIST_W - 12;

        // Line 1: World display name (+ invalid warning badge if failed validation)
        String displayName = resolveDisplayName(save, index);
        if (!save.passed_validation) {
            String reason = save.failed_validation_reason != null
                    ? save.failed_validation_reason
                    : "INVALID WORLD";
            String badge = EnumChatFormatting.DARK_GRAY + " | " + EnumChatFormatting.RED + reason;
            drawString(fontRenderer, ModernChrome.fit(fontRenderer, displayName + badge, maxTextW),
                    textX, y + 2, ModernChrome.TEXT_WHITE);
        } else {
            drawString(fontRenderer, ModernChrome.fit(fontRenderer, displayName, maxTextW),
                    textX, y + 2, ModernChrome.TEXT_WHITE);
        }

        // Line 2: Folder name + last played timestamp
        String folderAndDate = save.getFileName() + " ("
                + dateFormatter.format(new Date(save.getLastTimePlayed())) + ")";
        drawString(fontRenderer, ModernChrome.fit(fontRenderer, folderAndDate, maxTextW),
                textX, y + 13, 0x808080);

        // Line 3: Game mode + MITE tags (Skills, Cheats, Conversion)
        String meta = buildMetaLine(save);
        drawString(fontRenderer, ModernChrome.fit(fontRenderer, meta, maxTextW),
                textX, y + 23, 0x808080);

        if (hovered && !save.passed_validation) {
            return save.failed_validation_reason != null
                    ? save.failed_validation_reason
                    : I18n.getString("fish.singleplayer.invalid");
        }
        return null;
    }

    private String buildMetaLine(SaveFormatComparator save) {
        StringBuilder sb = new StringBuilder();
        if (save.requiresConversion()) {
            sb.append(localizedMustConvertText);
        } else {
            if (save.isHardcoreModeEnabled()) {
                sb.append(EnumChatFormatting.DARK_RED)
                        .append(I18n.getString("gameMode.hardcore"))
                        .append(EnumChatFormatting.RESET);
            } else {
                int id = save.getEnumGameType().getID();
                String mode = (id >= 0 && id < localizedGameModeText.length && localizedGameModeText[id] != null)
                        ? localizedGameModeText[id]
                        : save.getEnumGameType().getName();
                sb.append(mode);
            }
            if (save.areSkillsEnabled()) {
                sb.append(", ").append(I18n.getString("selectWorld.skills"));
            }
            if (save.getCheatsEnabled()) {
                sb.append(", ").append(I18n.getString("selectWorld.cheats"));
            }
        }
        return sb.toString();
    }
}
