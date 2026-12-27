package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiStats;
import net.minecraft.I18n;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.PlayerStatsHelper;
import net.minecraft.RenderHelper;
import net.minecraft.RenderItem;
import net.minecraft.StatBase;
import net.minecraft.StatCrafting;
import net.minecraft.StatFileWriter;
import net.minecraft.StatList;
import net.minecraft.Tessellator;
import net.minecraft.server.MinecraftServer;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Minecraft 26.1-aligned Statistics screen (General / Blocks / Items) with
 * modern translucent chrome, top category tabs, sticky sortable table headers,
 * item names alongside icons, and full MITE this-world/all-worlds support.
 */
@SuppressWarnings("unchecked")
public final class StatsScreen extends GuiStats {
    private static final RenderItem ITEM_RENDERER = new RenderItem();

    private static final int TAB_GENERAL = 0;
    private static final int TAB_BLOCKS = 1;
    private static final int TAB_ITEMS = 2;

    private static final int HEADER_H = 56;
    private static final int TABLE_HEADER_H = 24;
    private static final int FOOTER_H = ModernChrome.FOOTER_H;
    private static final int LIST_W = 310;
    private static final int GENERAL_ROW_H = 15;
    private static final int ITEM_ROW_H = 22;

    private static final int ID_DONE = 0;
    private static final int ID_TAB_GENERAL = 1;
    private static final int ID_TAB_BLOCKS = 2;
    private static final int ID_TAB_ITEMS = 3;
    private static final int ID_TOGGLE_SCOPE = 4;

    // Column right-edge X offsets relative to chrome.left (total width 310)
    private static final int COL_0_RIGHT = 204;
    private static final int COL_1_RIGHT = 256;
    private static final int COL_2_RIGHT = 306;
    private static final int[] COL_RIGHTS = {COL_0_RIGHT, COL_1_RIGHT, COL_2_RIGHT};

    private final GuiScreen parent;
    private final StatFileWriter statsWriter;
    private final ModernChrome chrome = new ModernChrome();

    private int activeTab = TAB_GENERAL;

    private final List<StatBase> generalEntries = new ArrayList<>();
    private final List<StatCrafting> blockEntries = new ArrayList<>();
    private final List<StatCrafting> itemEntries = new ArrayList<>();

    // Sorting state per table tab: sortCol in {-1, 0, 1, 2}, sortDir in {-1 (desc), 1 (asc), 0 (none)}
    private int blockSortCol = -1;
    private int blockSortDir = 0;
    private int itemSortCol = -1;
    private int itemSortDir = 0;

    private GuiButton tabGeneralBtn;
    private GuiButton tabBlocksBtn;
    private GuiButton tabItemsBtn;
    private GuiButton scopeToggleBtn;
    private GuiButton doneBtn;

    private int bodyTop;
    private int tableHeaderY;

    public StatsScreen(GuiScreen parent, StatFileWriter statFileWriter) {
        super(parent, statFileWriter);
        this.parent = parent;
        this.statsWriter = statFileWriter;
    }

    @Override
    public void initGui() {
        GuiStats.this_world_only = true;
        statsTitle = I18n.getString("gui.stats");
        buttonList.clear();

        int cx = width / 2;
        int tabY = 28;
        int tabW = 100;
        int tabGap = 5;
        int tabsLeft = cx - (tabW * 3 + tabGap * 2) / 2;

        tabGeneralBtn = new GuiButton(ID_TAB_GENERAL, tabsLeft, tabY, tabW, 20, I18n.getString("stat.generalButton"));
        tabBlocksBtn = new GuiButton(ID_TAB_BLOCKS, tabsLeft + tabW + tabGap, tabY, tabW, 20, I18n.getString("stat.blocksButton"));
        tabItemsBtn = new GuiButton(ID_TAB_ITEMS, tabsLeft + (tabW + tabGap) * 2, tabY, tabW, 20, I18n.getString("stat.itemsButton"));
        buttonList.add(tabGeneralBtn);
        buttonList.add(tabBlocksBtn);
        buttonList.add(tabItemsBtn);

        int footerTop = Math.max(HEADER_H + 48, height - FOOTER_H);
        int footerY = footerTop + (FOOTER_H - 20) / 2;

        if (Minecraft.inDevMode()) {
            scopeToggleBtn = new GuiButton(ID_TOGGLE_SCOPE, cx - 154, footerY, 150, 20, scopeButtonLabel());
            doneBtn = new GuiButton(ID_DONE, cx + 4, footerY, 150, 20, I18n.getString("gui.done"));
            buttonList.add(scopeToggleBtn);
            buttonList.add(doneBtn);
        } else {
            scopeToggleBtn = null;
            doneBtn = new GuiButton(ID_DONE, cx - 100, footerY, 200, 20, I18n.getString("gui.done"));
            buttonList.add(doneBtn);
        }

        rebuildEntries();
        updateLayout();
        updateTabButtonStates();
    }

    private void updateLayout() {
        chrome.width = width;
        chrome.height = height;
        chrome.left = (width - LIST_W) / 2;
        bodyTop = HEADER_H;
        tableHeaderY = bodyTop;
        chrome.listTop = (activeTab == TAB_GENERAL) ? bodyTop : bodyTop + TABLE_HEADER_H;
        chrome.listBottom = Math.max(chrome.listTop + 32, height - FOOTER_H);

        if (activeTab == TAB_GENERAL) {
            chrome.contentHeight = generalEntries.size() * GENERAL_ROW_H + 12;
        } else if (activeTab == TAB_BLOCKS) {
            chrome.contentHeight = blockEntries.size() * ITEM_ROW_H + 8;
        } else {
            chrome.contentHeight = itemEntries.size() * ITEM_ROW_H + 8;
        }
        chrome.clampScroll();
    }

    private void updateTabButtonStates() {
        tabGeneralBtn.enabled = true;
        tabBlocksBtn.enabled = !blockEntries.isEmpty();
        tabItemsBtn.enabled = !itemEntries.isEmpty();
    }

    private String scopeButtonLabel() {
        return I18n.getString(GuiStats.this_world_only ? "gui.stats.allWorlds" : "gui.stats.thisWorld");
    }

    private void rebuildEntries() {
        generalEntries.clear();
        if (StatList.generalStats != null) {
            generalEntries.addAll(StatList.generalStats);
        }

        blockEntries.clear();
        if (StatList.objectMineStats != null) {
            for (Object obj : StatList.objectMineStats) {
                if (!(obj instanceof StatCrafting stat)) continue;
                int id = stat.getItemID();
                if (hasAnyBlockStat(stat, id)) {
                    blockEntries.add(stat);
                }
            }
        }
        sortBlocks();

        itemEntries.clear();
        if (StatList.itemStats != null) {
            for (Object obj : StatList.itemStats) {
                if (!(obj instanceof StatCrafting stat)) continue;
                int id = stat.getItemID();
                if (hasAnyItemStat(stat, id)) {
                    itemEntries.add(stat);
                }
            }
        }
        sortItems();
    }

    private boolean hasAnyBlockStat(StatCrafting mineStat, int id) {
        return readStatValue(mineStat) > 0
                || readStatValue(safeArrayStat(StatList.objectUseStats, id)) > 0
                || readStatValue(safeArrayStat(StatList.objectCraftStats, id)) > 0;
    }

    private boolean hasAnyItemStat(StatCrafting useStat, int id) {
        return readStatValue(useStat) > 0
                || readStatValue(safeArrayStat(StatList.objectBreakStats, id)) > 0
                || readStatValue(safeArrayStat(StatList.objectCraftStats, id)) > 0;
    }

    private static StatBase safeArrayStat(StatBase[] array, int index) {
        if (array == null || index < 0 || index >= array.length) return null;
        return array[index];
    }

    private long readStatValue(StatBase stat) {
        if (stat == null) return 0L;
        if (GuiStats.this_world_only) {
            return PlayerStatsHelper.getValueOnClient(stat);
        }
        return statsWriter == null ? 0L : statsWriter.writeStat(stat);
    }

    private String formatGeneralValue(StatBase stat) {
        if (GuiStats.this_world_only) {
            if (stat == StatList.createWorldStat) {
                return MinecraftServer.getServer() == null ? "0" : "1";
            }
            if (stat == StatList.leaveGameStat) {
                return String.valueOf(PlayerStatsHelper.getValueOnClient(StatList.startGameStat) - 1L);
            }
            return stat.func_75968_a(PlayerStatsHelper.getValueOnClient(stat));
        }
        long val = statsWriter == null ? 0L : statsWriter.writeStat(stat);
        return stat.func_75968_a(val);
    }

    private void sortBlocks() {
        if (blockSortCol < 0 || blockSortDir == 0) return;
        final int col = blockSortCol;
        final int dir = blockSortDir;
        Collections.sort(blockEntries, new Comparator<StatCrafting>() {
            @Override
            public int compare(StatCrafting a, StatCrafting b) {
                long va = blockColValue(a, col);
                long vb = blockColValue(b, col);
                int cmp = Long.compare(va, vb);
                if (cmp != 0) return cmp * dir;
                return Integer.compare(a.getItemID(), b.getItemID());
            }
        });
    }

    private void sortItems() {
        if (itemSortCol < 0 || itemSortDir == 0) return;
        final int col = itemSortCol;
        final int dir = itemSortDir;
        Collections.sort(itemEntries, new Comparator<StatCrafting>() {
            @Override
            public int compare(StatCrafting a, StatCrafting b) {
                long va = itemColValue(a, col);
                long vb = itemColValue(b, col);
                int cmp = Long.compare(va, vb);
                if (cmp != 0) return cmp * dir;
                return Integer.compare(a.getItemID(), b.getItemID());
            }
        });
    }

    private long blockColValue(StatCrafting mineStat, int col) {
        int id = mineStat.getItemID();
        return switch (col) {
            case 0 -> readStatValue(safeArrayStat(StatList.objectCraftStats, id));
            case 1 -> readStatValue(safeArrayStat(StatList.objectUseStats, id));
            case 2 -> readStatValue(mineStat);
            default -> 0L;
        };
    }

    private long itemColValue(StatCrafting useStat, int col) {
        int id = useStat.getItemID();
        return switch (col) {
            case 0 -> readStatValue(safeArrayStat(StatList.objectBreakStats, id));
            case 1 -> readStatValue(safeArrayStat(StatList.objectCraftStats, id));
            case 2 -> readStatValue(useStat);
            default -> 0L;
        };
    }

    private void toggleSortColumn(int col) {
        if (activeTab == TAB_BLOCKS) {
            if (blockSortCol != col) {
                blockSortCol = col;
                blockSortDir = -1; // descending first
            } else if (blockSortDir == -1) {
                blockSortDir = 1; // ascending
            } else {
                blockSortCol = -1;
                blockSortDir = 0; // default
                rebuildEntries();
                return;
            }
            sortBlocks();
        } else if (activeTab == TAB_ITEMS) {
            if (itemSortCol != col) {
                itemSortCol = col;
                itemSortDir = -1;
            } else if (itemSortDir == -1) {
                itemSortDir = 1;
            } else {
                itemSortCol = -1;
                itemSortDir = 0;
                rebuildEntries();
                return;
            }
            sortItems();
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        switch (button.id) {
            case ID_DONE -> mc.displayGuiScreen(parent);
            case ID_TAB_GENERAL -> switchTab(TAB_GENERAL);
            case ID_TAB_BLOCKS -> switchTab(TAB_BLOCKS);
            case ID_TAB_ITEMS -> switchTab(TAB_ITEMS);
            case ID_TOGGLE_SCOPE -> {
                GuiStats.this_world_only = !GuiStats.this_world_only;
                if (scopeToggleBtn != null) {
                    scopeToggleBtn.displayString = scopeButtonLabel();
                }
                rebuildEntries();
                if ((activeTab == TAB_BLOCKS && blockEntries.isEmpty())
                        || (activeTab == TAB_ITEMS && itemEntries.isEmpty())) {
                    activeTab = TAB_GENERAL;
                }
                chrome.scrollY = 0;
                updateLayout();
                updateTabButtonStates();
            }
            default -> {}
        }
    }

    private void switchTab(int tab) {
        if (activeTab == tab) return;
        if (tab == TAB_BLOCKS && blockEntries.isEmpty()) return;
        if (tab == TAB_ITEMS && itemEntries.isEmpty()) return;
        activeTab = tab;
        chrome.scrollY = 0;
        updateLayout();
        updateTabButtonStates();
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        chrome.handleMouseWheel();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (chrome.startScrollbarDrag(mouseX, mouseY, button, LIST_W)) return;

        // Click on sticky table column headers to sort
        if (button == 0 && activeTab != TAB_GENERAL
                && mouseY >= tableHeaderY && mouseY < tableHeaderY + TABLE_HEADER_H) {
            for (int col = 0; col < 3; col++) {
                int iconX = chrome.left + COL_RIGHTS[col] - 18;
                int iconY = tableHeaderY + 3;
                if (mouseX >= iconX - 4 && mouseX <= iconX + 20 && mouseY >= iconY - 2 && mouseY <= iconY + 20) {
                    mc.sndManager.playSoundFX("random.click", 1.0f, 1.0f);
                    toggleSortColumn(col);
                    return;
                }
            }
        }

        super.mouseClicked(mouseX, mouseY, button);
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
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (chrome.handleScrollKeys(keyCode)) return;
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        // Translucent modern backdrop (header / body / footer)
        if (mc.theWorld != null) {
            drawRect(0, 0, width, bodyTop, 0x70000000);
            drawRect(0, bodyTop, width, chrome.listBottom, 0x8c000000);
            drawRect(0, chrome.listBottom, width, height, 0x70000000);
        } else if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, bodyTop, 0x55000000);
            drawRect(0, bodyTop, width, chrome.listBottom, 0x7a000000);
            drawRect(0, chrome.listBottom, width, height, 0x55000000);
        } else {
            drawDefaultBackground();
            drawRect(0, bodyTop, width, chrome.listBottom, 0x66000000);
        }

        String tooltip = null;

        // Sticky table column header for Blocks / Items
        if (activeTab != TAB_GENERAL) {
            tooltip = drawTableHeader(mouseX, mouseY);
        }

        // Scrollable list area with scissor clipping
        chrome.beginScissor(0, chrome.listTop, width, Math.max(1, chrome.listBottom - chrome.listTop));
        if (activeTab == TAB_GENERAL) {
            drawGeneralList(mouseX, mouseY);
        } else if (activeTab == TAB_BLOCKS) {
            String rowTip = drawItemTable(blockEntries, true, mouseX, mouseY);
            if (rowTip != null) tooltip = rowTip;
        } else {
            String rowTip = drawItemTable(itemEntries, false, mouseX, mouseY);
            if (rowTip != null) tooltip = rowTip;
        }
        chrome.endScissor();

        // Scrollbar
        chrome.drawScrollbar(mouseX, mouseY, LIST_W);

        // Header & footer chrome dividers + edge fades
        drawEdgeChrome();

        // Title
        drawCenteredString(fontRenderer, statsTitle, width / 2, 10, ModernChrome.TEXT_WHITE);

        // Buttons (tabs + footer)
        drawButtons(mouseX, mouseY);

        // Active tab bottom accent underline
        drawActiveTabAccent();

        // Hover tooltip on top of everything
        if (tooltip != null) {
            chrome.drawTooltip(fontRenderer, tooltip, mouseX, mouseY);
        }
    }

    private void drawEdgeChrome() {
        int topDividerY = bodyTop;
        drawGradientRect(0, chrome.listTop, width, chrome.listTop + 4, 0x66000000, 0x00000000);
        drawGradientRect(0, chrome.listBottom - 4, width, chrome.listBottom, 0x00000000, 0x66000000);

        drawRect(0, topDividerY - 2, width, topDividerY - 1, 0xaa000000);
        drawRect(0, topDividerY - 1, width, topDividerY, 0x38ffffff);

        drawRect(0, chrome.listBottom, width, chrome.listBottom + 1, 0x38ffffff);
        drawRect(0, chrome.listBottom + 1, width, chrome.listBottom + 2, 0xaa000000);
    }

    private void drawActiveTabAccent() {
        GuiButton active = activeTab == TAB_GENERAL ? tabGeneralBtn
                : (activeTab == TAB_BLOCKS ? tabBlocksBtn : tabItemsBtn);
        if (active == null) return;
        int x0 = active.xPosition + 6;
        int x1 = active.xPosition + 100 - 6;
        int y = active.yPosition + 18;
        drawRect(x0, y, x1, y + 1, 0xffffffff);
    }

    private void drawButtons(int mouseX, int mouseY) {
        for (Object obj : buttonList) {
            ((GuiButton) obj).drawButton(mc, mouseX, mouseY);
        }
    }

    private void drawGeneralList(int mouseX, int mouseY) {
        int y = chrome.listTop + 6 - (int) Math.round(chrome.scrollY);
        int left = chrome.left;
        int right = left + LIST_W;
        boolean inList = chrome.isMouseInList(mouseY);

        for (int i = 0; i < generalEntries.size(); i++) {
            int rowTop = y + i * GENERAL_ROW_H;
            int rowBottom = rowTop + GENERAL_ROW_H;
            if (rowBottom < chrome.listTop || rowTop > chrome.listBottom) continue;

            boolean hover = inList && mouseX >= left && mouseX < right && mouseY >= rowTop && mouseY < rowBottom;
            if (hover) {
                chrome.drawRowHighlight(left, rowTop, LIST_W, GENERAL_ROW_H, false);
            } else if ((i & 1) == 0) {
                drawRect(left, rowTop, right, rowBottom, 0x22000000);
            }

            StatBase stat = generalEntries.get(i);
            String name = I18n.getString(stat.getName());
            String value = formatGeneralValue(stat);
            int color = (i & 1) == 0 ? ModernChrome.TEXT_WHITE : 0xb8b8b8;

            int valW = fontRenderer.getStringWidth(value);
            int maxNameW = LIST_W - valW - 18;
            String fittedName = ModernChrome.fit(fontRenderer, name, maxNameW);

            int textY = rowTop + (GENERAL_ROW_H - 8) / 2;
            drawString(fontRenderer, fittedName, left + 6, textY, color);
            drawString(fontRenderer, value, right - 6 - valW, textY, color);
        }
    }

    private String drawTableHeader(int mouseX, int mouseY) {
        int left = chrome.left;
        int right = left + LIST_W;
        drawRect(0, tableHeaderY, width, tableHeaderY + TABLE_HEADER_H, 0x44000000);
        drawRect(0, tableHeaderY + TABLE_HEADER_H - 1, width, tableHeaderY + TABLE_HEADER_H, 0x28ffffff);

        String labelKey = activeTab == TAB_BLOCKS ? "stat.blocksButton" : "stat.itemsButton";
        drawString(fontRenderer, I18n.getString(labelKey), left + 6, tableHeaderY + 8, ModernChrome.TEXT_HEADER);

        int[] iconUs = (activeTab == TAB_BLOCKS) ? new int[]{18, 36, 54} : new int[]{72, 18, 36};
        String[] tipKeys = (activeTab == TAB_BLOCKS)
                ? new String[]{"stat.crafted", "stat.used", "stat.mined"}
                : new String[]{"stat.depleted", "stat.crafted", "stat.used"};
        int sortCol = (activeTab == TAB_BLOCKS) ? blockSortCol : itemSortCol;
        int sortDir = (activeTab == TAB_BLOCKS) ? blockSortDir : itemSortDir;

        String hoveredTip = null;
        for (int col = 0; col < 3; col++) {
            int iconX = left + COL_RIGHTS[col] - 18;
            int iconY = tableHeaderY + 3;
            boolean hover = mouseX >= iconX - 4 && mouseX <= iconX + 20
                    && mouseY >= tableHeaderY && mouseY < tableHeaderY + TABLE_HEADER_H;
            boolean sorted = (sortCol == col && sortDir != 0);

            if (hover || sorted) {
                drawRect(iconX - 2, iconY - 1, iconX + 20, iconY + 19, sorted ? 0x38ffffff : 0x24ffffff);
            }

            // Draw button plate + stat icon from Gui.statIcons
            drawStatSprite(iconX, iconY, 0, sorted ? 0 : 18);
            drawStatSprite(iconX, iconY, iconUs[col], 18);

            // Sort direction badge
            if (sorted) {
                String arrow = sortDir < 0 ? "v" : "^";
                drawString(fontRenderer, arrow, iconX - 8, iconY + 5, 0xffffd866);
            }

            if (hover) {
                hoveredTip = I18n.getString(tipKeys[col]);
            }
        }
        return hoveredTip;
    }

    private String drawItemTable(List<StatCrafting> entries, boolean isBlocks, int mouseX, int mouseY) {
        int left = chrome.left;
        int right = left + LIST_W;

        if (entries.isEmpty()) {
            int midY = chrome.listTop + (chrome.listBottom - chrome.listTop) / 2 - 4;
            drawCenteredString(fontRenderer, I18n.getString("fish.stats.empty"), width / 2, midY, ModernChrome.TEXT_MUTED);
            return null;
        }

        int startY = chrome.listTop + 4 - (int) Math.round(chrome.scrollY);
        boolean inList = chrome.isMouseInList(mouseY);
        String hoveredTip = null;

        for (int i = 0; i < entries.size(); i++) {
            int rowTop = startY + i * ITEM_ROW_H;
            int rowBottom = rowTop + ITEM_ROW_H;
            if (rowBottom < chrome.listTop || rowTop > chrome.listBottom) continue;

            boolean hover = inList && mouseX >= left && mouseX < right && mouseY >= rowTop && mouseY < rowBottom;
            if (hover) {
                chrome.drawRowHighlight(left, rowTop, LIST_W, ITEM_ROW_H, false);
            } else if ((i & 1) == 0) {
                drawRect(left, rowTop, right, rowBottom, 0x22000000);
            }

            StatCrafting entry = entries.get(i);
            int itemId = entry.getItemID();
            int iconX = left + 4;
            int iconY = rowTop + 2;

            drawItemSlotIcon(iconX, iconY, itemId);

            String itemName = resolveItemName(itemId);
            int nameX = iconX + 24;
            int maxNameW = (left + COL_0_RIGHT - 48) - nameX;
            String fittedName = ModernChrome.fit(fontRenderer, itemName, Math.max(40, maxNameW));
            int textY = rowTop + (ITEM_ROW_H - 8) / 2;
            int rowColor = (i & 1) == 0 ? ModernChrome.TEXT_WHITE : 0xb8b8b8;
            drawString(fontRenderer, fittedName, nameX, textY, rowColor);

            StatBase c0 = isBlocks ? safeArrayStat(StatList.objectCraftStats, itemId) : safeArrayStat(StatList.objectBreakStats, itemId);
            StatBase c1 = isBlocks ? safeArrayStat(StatList.objectUseStats, itemId) : safeArrayStat(StatList.objectCraftStats, itemId);
            StatBase c2 = entry;

            drawStatCell(c0, left + COL_0_RIGHT, textY, rowColor);
            drawStatCell(c1, left + COL_1_RIGHT, textY, rowColor);
            drawStatCell(c2, left + COL_2_RIGHT, textY, rowColor);

            if (hover && !itemName.isEmpty() && mouseX < left + COL_0_RIGHT - 36) {
                hoveredTip = itemName;
            }
        }
        return hoveredTip;
    }

    private void drawStatCell(StatBase stat, int rightX, int textY, int color) {
        if (stat == null) {
            int dashW = fontRenderer.getStringWidth("-");
            drawString(fontRenderer, "-", rightX - dashW, textY, 0x606060);
            return;
        }
        long val = readStatValue(stat);
        String text = val > 0 ? stat.func_75968_a(val) : "-";
        int cellColor = val > 0 ? color : 0x606060;
        int w = fontRenderer.getStringWidth(text);
        drawString(fontRenderer, text, rightX - w, textY, cellColor);
    }

    private String resolveItemName(int itemId) {
        Item item = Item.getItem(itemId);
        if (item == null) return "";
        String key = item.getUnlocalizedName() + ".name";
        String localized = I18n.getString(key);
        return localized == null ? "" : localized.trim();
    }

    private void drawItemSlotIcon(int x, int y, int itemId) {
        drawStatSprite(x, y, 0, 0);
        Item item = Item.getItem(itemId);
        if (item == null) return;
        ItemStack stack = item.getItemStackForStatsIcon();
        if (stack == null) return;

        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.enableGUIStandardItemLighting();
        ITEM_RENDERER.renderItemIntoGUI(fontRenderer, mc.getTextureManager(), stack, x + 1, y + 1);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
    }

    private void drawStatSprite(int x, int y, int u, int v) {
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        mc.getTextureManager().bindTexture(statIcons);
        float scale = 0.0078125f;
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + 18, zLevel, u * scale, (v + 18) * scale);
        t.addVertexWithUV(x + 18, y + 18, zLevel, (u + 18) * scale, (v + 18) * scale);
        t.addVertexWithUV(x + 18, y, zLevel, (u + 18) * scale, v * scale);
        t.addVertexWithUV(x, y, zLevel, u * scale, v * scale);
        t.draw();
    }
}
