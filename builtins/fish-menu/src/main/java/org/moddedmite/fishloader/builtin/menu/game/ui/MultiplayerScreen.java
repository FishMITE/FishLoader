package org.moddedmite.fishloader.builtin.menu.game.ui;

import net.minecraft.ChatAllowedCharacters;
import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiButton;
import net.minecraft.GuiConnecting;
import net.minecraft.GuiMultiplayer;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.LanServer;
import net.minecraft.LanServerList;
import net.minecraft.MathHelper;
import net.minecraft.Packet;
import net.minecraft.Packet254ServerPing;
import net.minecraft.ServerAddress;
import net.minecraft.ServerData;
import net.minecraft.ServerList;
import net.minecraft.ThreadLanServerFind;
import org.lwjgl.input.Keyboard;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Minecraft 26.1-style Multiplayer server selection screen with synchronized
 * title-screen panorama, modern Header/Body/Footer layout, server cards with
 * hover play/reorder overlays, 5-bar signal strength indicators, async pinging,
 * live LAN discovery, keyboard navigation/reordering, and modern sub-screens.
 */
@SuppressWarnings("unchecked")
public final class MultiplayerScreen extends GuiMultiplayer {
    private static final int PROTOCOL_VERSION = 78;

    private static final int HEADER_H = 33;
    private static final int FOOTER_H = 64;
    private static final int LIST_W = 308;
    private static final int ROW_H = 36;
    private static final int LAN_HEADER_H = 26;
    private static final int ICON_SIZE = 32;

    private static final int ID_JOIN = 1;
    private static final int ID_DIRECT = 4;
    private static final int ID_ADD = 3;
    private static final int ID_EDIT = 7;
    private static final int ID_DELETE = 2;
    private static final int ID_REFRESH = 8;
    private static final int ID_CANCEL = 0;

    private static final AtomicInteger PINGER_COUNTER = new AtomicInteger();

    private final GuiScreen parent;
    private final ModernChrome chrome = new ModernChrome();

    private ServerList serverList;
    private LanServerList lanServerList;
    private ThreadLanServerFind lanDetector;
    private List<LanServer> lanServers = Collections.emptyList();
    private ExecutorService pingerPool;

    private int selectedIndex = -1; // [0..serverCount-1] = internet, [serverCount..] = LAN
    private long lastClickTime;
    private int lastClickIndex = -1;
    private int ticksOpened;
    private boolean initialized;

    private GuiButton joinButton;
    private GuiButton directButton;
    private GuiButton addButton;
    private GuiButton editButton;
    private GuiButton deleteButton;
    private GuiButton refreshButton;
    private GuiButton cancelButton;
    private String screenTitle = "Play Multiplayer";

    public MultiplayerScreen(GuiScreen parent) {
        super(parent);
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        screenTitle = I18n.getString("multiplayer.title");
        buttonList.clear();

        if (!initialized) {
            initialized = true;
            serverList = new ServerList(mc);
            serverList.loadServerList();
            startLanScanner();
        }
        ensurePingerPool();

        layoutChrome();

        // 2-row MC 26.1 footer bar (308px total width)
        int row1Y = chrome.listBottom + 8;
        int row2Y = row1Y + 24;
        int left = width / 2 - 154;

        joinButton = new GuiButton(ID_JOIN, left, row1Y, 100, 20, I18n.getString("selectServer.select"));
        directButton = new GuiButton(ID_DIRECT, left + 104, row1Y, 100, 20, I18n.getString("selectServer.direct"));
        addButton = new GuiButton(ID_ADD, left + 208, row1Y, 100, 20, I18n.getString("selectServer.add"));

        editButton = new GuiButton(ID_EDIT, left, row2Y, 74, 20, I18n.getString("selectServer.edit"));
        deleteButton = new GuiButton(ID_DELETE, left + 78, row2Y, 74, 20, I18n.getString("selectServer.delete"));
        refreshButton = new GuiButton(ID_REFRESH, left + 156, row2Y, 74, 20, I18n.getString("selectServer.refresh"));
        cancelButton = new GuiButton(ID_CANCEL, left + 234, row2Y, 74, 20, I18n.getString("gui.cancel"));

        buttonList.add(joinButton);
        buttonList.add(directButton);
        buttonList.add(addButton);
        buttonList.add(editButton);
        buttonList.add(deleteButton);
        buttonList.add(refreshButton);
        buttonList.add(cancelButton);

        clampSelection();
        updateContentHeight();
        updateButtonStates();
    }

    private void layoutChrome() {
        chrome.width = width;
        chrome.height = height;
        chrome.left = (width - LIST_W) / 2;
        chrome.listTop = HEADER_H;
        chrome.listBottom = Math.max(HEADER_H + 48, height - FOOTER_H);
        updateContentHeight();
    }

    private void updateContentHeight() {
        int internetCount = serverList != null ? serverList.countServers() : 0;
        int lanCount = lanServers.size();
        chrome.contentHeight = 6 + internetCount * ROW_H + LAN_HEADER_H + lanCount * ROW_H + 8;
        chrome.clampScroll();
    }

    private void startLanScanner() {
        stopLanScanner();
        lanServerList = new LanServerList();
        lanServers = Collections.emptyList();
        try {
            lanDetector = new ThreadLanServerFind(lanServerList);
            lanDetector.start();
        } catch (Exception ignored) {
            lanDetector = null;
        }
    }

    private void stopLanScanner() {
        if (lanDetector != null) {
            lanDetector.interrupt();
            lanDetector = null;
        }
    }

    private void ensurePingerPool() {
        if (pingerPool == null || pingerPool.isShutdown()) {
            pingerPool = Executors.newFixedThreadPool(5, r -> {
                Thread t = new Thread(r, "FishServerPinger-" + PINGER_COUNTER.incrementAndGet());
                t.setDaemon(true);
                return t;
            });
        }
    }

    private void shutdownPingerPool() {
        if (pingerPool != null) {
            pingerPool.shutdownNow();
            pingerPool = null;
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        stopLanScanner();
        shutdownPingerPool();
    }

    @Override
    public void updateScreen() {
        ticksOpened++;
        PanoramaBridge.Holder.tick(mc);
        if (lanServerList != null && lanServerList.getWasUpdated()) {
            List<?> raw = lanServerList.getLanServers();
            List<LanServer> copy = new ArrayList<>(raw.size());
            for (Object obj : raw) {
                if (obj instanceof LanServer lan) {
                    copy.add(lan);
                }
            }
            lanServers = copy;
            lanServerList.setWasNotUpdated();
            clampSelection();
            updateContentHeight();
            updateButtonStates();
        }
    }

    private int internetCount() {
        return serverList != null ? serverList.countServers() : 0;
    }

    private int totalSelectable() {
        return internetCount() + lanServers.size();
    }

    private void clampSelection() {
        int total = totalSelectable();
        if (selectedIndex >= total) {
            selectedIndex = total - 1;
        }
    }

    private boolean isInternetSelected() {
        return selectedIndex >= 0 && selectedIndex < internetCount();
    }

    private boolean isEditableInternetSelected() {
        return isInternetSelected() && !serverList.getServerData(selectedIndex).is_preset;
    }

    private boolean isLanSelected() {
        int count = internetCount();
        return selectedIndex >= count && selectedIndex < count + lanServers.size();
    }

    private void updateButtonStates() {
        if (joinButton != null) {
            joinButton.enabled = isInternetSelected() || isLanSelected();
        }
        boolean editable = isEditableInternetSelected();
        if (editButton != null) {
            editButton.enabled = editable;
        }
        if (deleteButton != null) {
            deleteButton.enabled = editable;
        }
    }

    private void scrollSelectionIntoView() {
        if (selectedIndex < 0) return;
        int rowTop = rowContentY(selectedIndex);
        int rowBottom = rowTop + ROW_H;
        int viewH = chrome.listBottom - chrome.listTop;
        if (rowTop < chrome.scrollY) {
            chrome.scrollY = rowTop - 4;
        } else if (rowBottom > chrome.scrollY + viewH) {
            chrome.scrollY = rowBottom - viewH + 4;
        }
        chrome.clampScroll();
    }

    private int rowContentY(int index) {
        int count = internetCount();
        if (index < count) {
            return 6 + index * ROW_H;
        }
        return 6 + count * ROW_H + LAN_HEADER_H + (index - count) * ROW_H;
    }

    private boolean canMoveUp(int index) {
        if (index <= 0 || index >= internetCount()) return false;
        return !serverList.getServerData(index).is_preset && !serverList.getServerData(index - 1).is_preset;
    }

    private boolean canMoveDown(int index) {
        if (index < 0 || index >= internetCount() - 1) return false;
        return !serverList.getServerData(index).is_preset && !serverList.getServerData(index + 1).is_preset;
    }

    private void swapServers(int a, int b) {
        serverList.swapServers(a, b);
        serverList.saveServerList();
        selectedIndex = b;
        scrollSelectionIntoView();
        updateButtonStates();
    }

    private void refreshAll() {
        shutdownPingerPool();
        ensurePingerPool();
        serverList = new ServerList(mc);
        serverList.loadServerList();
        startLanScanner();
        clampSelection();
        updateContentHeight();
        updateButtonStates();
    }

    void joinServer(ServerData data) {
        if (data == null || data.serverIP == null || data.serverIP.trim().isEmpty()) return;
        stopLanScanner();
        shutdownPingerPool();
        mc.displayGuiScreen(new GuiConnecting(this, mc, data));
    }

    private void joinSelected() {
        if (isInternetSelected()) {
            joinServer(serverList.getServerData(selectedIndex));
        } else if (isLanSelected()) {
            LanServer lan = lanServers.get(selectedIndex - internetCount());
            joinServer(new ServerData(lan.getServerMotd(), lan.getServerIpPort(), true));
        }
    }

    void onAddServerConfirmed(ServerData data) {
        serverList.addServerData(data);
        serverList.saveServerList();
        selectedIndex = serverList.countServers() - 1;
        mc.displayGuiScreen(this);
        scrollSelectionIntoView();
    }

    void onEditServerConfirmed(int index, ServerData edited) {
        if (index >= 0 && index < internetCount()) {
            ServerData target = serverList.getServerData(index);
            target.serverName = edited.serverName;
            target.serverIP = edited.serverIP;
            target.setHideAddress(edited.isHidingAddress());
            target.field_78841_f = false;
            target.pingToServer = 0L;
            target.serverMOTD = null;
            target.populationInfo = null;
            serverList.saveServerList();
        }
        mc.displayGuiScreen(this);
    }

    void onDeleteServerConfirmed(int index) {
        if (index >= 0 && index < internetCount()) {
            serverList.removeServerData(index);
            serverList.saveServerList();
            selectedIndex = -1;
        }
        mc.displayGuiScreen(this);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        switch (button.id) {
            case ID_JOIN -> joinSelected();
            case ID_DIRECT -> {
                ServerData direct = new ServerData(
                        I18n.getString("selectServer.defaultName"),
                        mc.gameSettings.lastServer == null ? "" : mc.gameSettings.lastServer
                );
                mc.displayGuiScreen(new DirectConnectScreen(this, direct));
            }
            case ID_ADD -> {
                ServerData created = new ServerData(I18n.getString("selectServer.defaultName"), "");
                mc.displayGuiScreen(new EditServerScreen(this, created, -1));
            }
            case ID_EDIT -> {
                if (isEditableInternetSelected()) {
                    ServerData orig = serverList.getServerData(selectedIndex);
                    ServerData copy = new ServerData(orig.serverName, orig.serverIP);
                    copy.setHideAddress(orig.isHidingAddress());
                    mc.displayGuiScreen(new EditServerScreen(this, copy, selectedIndex));
                }
            }
            case ID_DELETE -> {
                if (isEditableInternetSelected()) {
                    ServerData target = serverList.getServerData(selectedIndex);
                    mc.displayGuiScreen(new ConfirmDeleteServerScreen(this, target.serverName, selectedIndex));
                }
            }
            case ID_REFRESH -> refreshAll();
            case ID_CANCEL -> mc.displayGuiScreen(parent);
            default -> { }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        chrome.handleMouseWheel();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (chrome.startScrollbarDrag(mouseX, mouseY, button, LIST_W)) {
            return;
        }
        if (button == 0) {
            // Footer buttons
            for (Object obj : buttonList) {
                GuiButton btn = (GuiButton) obj;
                if (btn.mousePressed(mc, mouseX, mouseY)) {
                    mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                    actionPerformed(btn);
                    return;
                }
            }

            // Server list rows
            if (chrome.isMouseInList(mouseY) && mouseX >= chrome.left && mouseX < chrome.left + LIST_W) {
                int clicked = findRowAt(mouseY);
                if (clicked >= 0) {
                    int rowY = chrome.listTop + rowContentY(clicked) - (int) Math.round(chrome.scrollY);
                    int iconX = chrome.left + 2;
                    int iconY = rowY + 2;
                    int relX = mouseX - iconX;
                    int relY = mouseY - iconY;

                    // Check icon hover overlay actions (Play / Move Up / Move Down)
                    if (relX >= 0 && relX < ICON_SIZE && relY >= 0 && relY < ICON_SIZE) {
                        boolean internet = clicked < internetCount();
                        if (internet && relX < 16) {
                            if (relY < 16 && canMoveUp(clicked)) {
                                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                                swapServers(clicked, clicked - 1);
                                return;
                            }
                            if (relY >= 16 && canMoveDown(clicked)) {
                                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                                swapServers(clicked, clicked + 1);
                                return;
                            }
                        } else if (!internet || relX >= 16) {
                            selectedIndex = clicked;
                            updateButtonStates();
                            mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                            joinSelected();
                            return;
                        }
                    }

                    long now = System.currentTimeMillis();
                    boolean doubleClick = (clicked == lastClickIndex && now - lastClickTime < 300L);
                    lastClickIndex = clicked;
                    lastClickTime = now;

                    selectedIndex = clicked;
                    updateButtonStates();
                    if (doubleClick) {
                        mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                        joinSelected();
                    }
                    return;
                }
            }
        }
    }

    private int findRowAt(int mouseY) {
        int scroll = (int) Math.round(chrome.scrollY);
        int total = totalSelectable();
        for (int i = 0; i < total; i++) {
            int y = chrome.listTop + rowContentY(i) - scroll;
            if (mouseY >= y && mouseY < y + ROW_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (chrome.dragScrollbar(mouseY)) return;
        super.mouseClickMove(mouseX, mouseY, button, time);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (button == 0) {
            chrome.releaseScrollbar();
        }
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char key, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
            if (joinButton != null && joinButton.enabled) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
                joinSelected();
            }
            return;
        }
        if (code == Keyboard.KEY_UP) {
            if (isShiftKeyDown() && canMoveUp(selectedIndex)) {
                swapServers(selectedIndex, selectedIndex - 1);
            } else if (totalSelectable() > 0) {
                selectedIndex = selectedIndex <= 0 ? 0 : selectedIndex - 1;
                scrollSelectionIntoView();
                updateButtonStates();
            }
            return;
        }
        if (code == Keyboard.KEY_DOWN) {
            if (isShiftKeyDown() && canMoveDown(selectedIndex)) {
                swapServers(selectedIndex, selectedIndex + 1);
            } else if (totalSelectable() > 0) {
                int max = totalSelectable() - 1;
                selectedIndex = selectedIndex < 0 ? 0 : Math.min(max, selectedIndex + 1);
                scrollSelectionIntoView();
                updateButtonStates();
            }
            return;
        }
        if (code == Keyboard.KEY_F5) {
            refreshAll();
            return;
        }
        chrome.handleScrollKeys(code);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        chrome.drawBackdrop(this, mc, mouseX, mouseY, partialTick);

        String hoveredTooltip = null;
        boolean inList = chrome.isMouseInList(mouseY);
        int scroll = (int) Math.round(chrome.scrollY);
        int internetCount = internetCount();

        chrome.beginScissor(0, chrome.listTop, width, chrome.listBottom - chrome.listTop);

        // Internet server cards
        for (int i = 0; i < internetCount; i++) {
            int rowY = chrome.listTop + rowContentY(i) - scroll;
            if (rowY + ROW_H < chrome.listTop || rowY > chrome.listBottom) continue;
            ServerData data = serverList.getServerData(i);
            ensurePingStarted(data);
            String tip = drawInternetServerRow(i, data, chrome.left, rowY, mouseX, mouseY, inList);
            if (tip != null) hoveredTooltip = tip;
        }

        // LAN section header
        int lanHeaderY = chrome.listTop + 6 + internetCount * ROW_H - scroll;
        if (lanHeaderY + LAN_HEADER_H >= chrome.listTop && lanHeaderY <= chrome.listBottom) {
            drawLanScannerHeader(lanHeaderY);
        }

        // LAN server cards
        for (int j = 0; j < lanServers.size(); j++) {
            int idx = internetCount + j;
            int rowY = chrome.listTop + rowContentY(idx) - scroll;
            if (rowY + ROW_H < chrome.listTop || rowY > chrome.listBottom) continue;
            drawLanServerRow(idx, lanServers.get(j), chrome.left, rowY, mouseX, mouseY, inList);
        }

        chrome.endScissor();

        chrome.drawScrollbar(mouseX, mouseY, LIST_W);
        chrome.drawHeaderAndFooterChrome();
        chrome.drawTitle(fontRenderer, screenTitle);

        for (Object obj : buttonList) {
            ((GuiButton) obj).drawButton(mc, mouseX, mouseY);
        }

        if (hoveredTooltip != null && !chrome.draggingScroll) {
            chrome.drawTooltip(fontRenderer, hoveredTooltip, mouseX, mouseY);
        }
    }

    private String drawInternetServerRow(int index, ServerData data, int x, int y, int mouseX, int mouseY, boolean inList) {
        boolean selected = (index == selectedIndex);
        boolean hovered = inList && mouseX >= x && mouseX < x + LIST_W && mouseY >= y && mouseY < y + ROW_H;

        drawRowFrame(x, y, selected, hovered);

        int iconX = x + 2;
        int iconY = y + 2;
        drawServerIcon(iconX, iconY, false);

        if (hovered) {
            drawIconOverlay(iconX, iconY, true, canMoveUp(index), canMoveDown(index), mouseX, mouseY);
        }

        // Top-right ping bars & status
        int signalX = x + LIST_W - 15;
        int signalY = y + 3;
        boolean protocolMismatch = data.field_78841_f && data.pingToServer >= 0L && data.field_82821_f != PROTOCOL_VERSION;
        boolean pinging = data.field_78841_f && data.pingToServer == -2L;
        boolean failed = data.field_78841_f && data.pingToServer < 0L && !pinging;

        String rightStatus;
        if (protocolMismatch) {
            rightStatus = EnumChatFormatting.DARK_RED + (data.gameVersion != null && !data.gameVersion.isEmpty() ? data.gameVersion : "Outdated");
        } else {
            rightStatus = data.populationInfo != null ? data.populationInfo : "";
        }
        int rightStatusW = fontRenderer.getStringWidth(rightStatus);
        if (!rightStatus.isEmpty()) {
            fontRenderer.drawStringWithShadow(rightStatus, signalX - 5 - rightStatusW, y + 3, ModernChrome.TEXT_MUTED);
        }

        drawSignalBars(signalX, signalY, pinging, failed || protocolMismatch, data.pingToServer);

        // Server name
        int textX = x + ICON_SIZE + 6;
        int nameMaxW = Math.max(40, (signalX - 8 - rightStatusW) - textX);
        fontRenderer.drawStringWithShadow(ModernChrome.fit(fontRenderer, data.serverName, nameMaxW), textX, y + 3, ModernChrome.TEXT_WHITE);

        // MOTD (up to 2 lines)
        String motd = data.serverMOTD;
        if (motd == null || motd.isEmpty()) {
            motd = pinging
                    ? EnumChatFormatting.GRAY + OptionsScreen.tr("fish.multiplayer.pinging", "Pinging...")
                    : "";
        }
        int motdMaxW = LIST_W - ICON_SIZE - 12;
        List<String> lines = fontRenderer.listFormattedStringToWidth(motd, motdMaxW);
        for (int line = 0; line < Math.min(2, lines.size()); line++) {
            fontRenderer.drawString(lines.get(line), textX, y + 14 + line * 10, 0x808080);
        }

        // Hover tooltip over signal icon
        if (inList && mouseX >= signalX - 2 && mouseX <= x + LIST_W && mouseY >= signalY - 1 && mouseY <= signalY + 11) {
            if (pinging) {
                return OptionsScreen.tr("fish.multiplayer.pinging", "Pinging...");
            }
            if (failed) {
                return OptionsScreen.tr("fish.multiplayer.no_connection", "(no connection)");
            }
            if (protocolMismatch) {
                return OptionsScreen.tr("fish.multiplayer.incompatible", "Incompatible version")
                        + (data.gameVersion != null && !data.gameVersion.isEmpty() ? " (" + data.gameVersion + ")" : "");
            }
            return data.pingToServer + " ms";
        }
        return null;
    }

    private void drawLanScannerHeader(int y) {
        String label = I18n.getString("lanServer.scanning");
        if (label == null || label.equals("lanServer.scanning")) {
            label = "Scanning for games on your local network";
        }
        String dots = switch ((int) ((System.currentTimeMillis() / 300L) % 4L)) {
            case 1, 3 -> "o O o";
            case 2 -> "o o O";
            default -> "O o o";
        };
        drawCenteredString(fontRenderer, label, width / 2, y + 3, ModernChrome.TEXT_WHITE);
        drawCenteredString(fontRenderer, dots, width / 2, y + 14, 0x808080);
    }

    private void drawLanServerRow(int index, LanServer lan, int x, int y, int mouseX, int mouseY, boolean inList) {
        boolean selected = (index == selectedIndex);
        boolean hovered = inList && mouseX >= x && mouseX < x + LIST_W && mouseY >= y && mouseY < y + ROW_H;

        drawRowFrame(x, y, selected, hovered);

        int iconX = x + 2;
        int iconY = y + 2;
        drawServerIcon(iconX, iconY, true);
        if (hovered) {
            drawIconOverlay(iconX, iconY, false, false, false, mouseX, mouseY);
        }

        int textX = x + ICON_SIZE + 6;
        int textMaxW = LIST_W - ICON_SIZE - 12;
        String title = I18n.getString("lanServer.title");
        if (title == null || title.equals("lanServer.title")) title = "LAN World";

        fontRenderer.drawStringWithShadow(ModernChrome.fit(fontRenderer, title, textMaxW), textX, y + 3, ModernChrome.TEXT_WHITE);
        fontRenderer.drawString(ModernChrome.fit(fontRenderer, lan.getServerMotd(), textMaxW), textX, y + 14, 0x808080);

        String addr = mc.gameSettings.hideServerAddress
                ? I18n.getString("selectServer.hiddenAddress")
                : lan.getServerIpPort();
        fontRenderer.drawString(ModernChrome.fit(fontRenderer, addr, textMaxW), textX, y + 24, 0x606060);
    }

    private void drawRowFrame(int x, int y, boolean selected, boolean hovered) {
        if (selected) {
            drawRect(x, y, x + LIST_W, y + ROW_H, 0x99000000);
            drawRect(x, y, x + LIST_W, y + 1, 0xffffffff);
            drawRect(x, y + ROW_H - 1, x + LIST_W, y + ROW_H, 0xffffffff);
            drawRect(x, y, x + 1, y + ROW_H, 0xffffffff);
            drawRect(x + LIST_W - 1, y, x + LIST_W, y + ROW_H, 0xffffffff);
        } else if (hovered) {
            drawRect(x, y, x + LIST_W, y + ROW_H, 0x44ffffff);
        }
    }

    private void drawServerIcon(int x, int y, boolean lan) {
        // Modern clean 32x32 server emblem (dark slate card with crisp pixel globe/server glyph)
        drawRect(x, y, x + ICON_SIZE, y + ICON_SIZE, lan ? 0xff1e2d24 : 0xff222630);
        drawRect(x, y, x + ICON_SIZE, y + 1, 0x55ffffff);
        drawRect(x, y + ICON_SIZE - 1, x + ICON_SIZE, y + ICON_SIZE, 0x55000000);
        drawRect(x, y, x + 1, y + ICON_SIZE, 0x44ffffff);
        drawRect(x + ICON_SIZE - 1, y, x + ICON_SIZE, y + ICON_SIZE, 0x55000000);

        int accent = lan ? 0xff6ee7a8 : 0xff8ab4f8;
        int rack = 0xff3b4252;
        // Two stacked server blades with status LEDs
        drawRect(x + 6, y + 7, x + 26, y + 14, rack);
        drawRect(x + 6, y + 18, x + 26, y + 25, rack);
        drawRect(x + 8, y + 9, x + 11, y + 12, accent);
        drawRect(x + 8, y + 20, x + 11, y + 23, accent);
        drawRect(x + 14, y + 10, x + 24, y + 11, 0x88ffffff);
        drawRect(x + 14, y + 21, x + 24, y + 22, 0x88ffffff);
    }

    private void drawIconOverlay(int x, int y, boolean internet, boolean canUp, boolean canDown, int mouseX, int mouseY) {
        drawRect(x, y, x + ICON_SIZE, y + ICON_SIZE, 0xa0000000);
        int relX = mouseX - x;
        int relY = mouseY - y;
        boolean inIcon = relX >= 0 && relX < ICON_SIZE && relY >= 0 && relY < ICON_SIZE;

        if (internet) {
            if (canUp) {
                boolean hoverUp = inIcon && relX < 16 && relY < 16;
                drawTriangleUp(x + 8, y + 5, 5, hoverUp ? 0xffffff80 : 0xffe0e0e0);
            }
            if (canDown) {
                boolean hoverDown = inIcon && relX < 16 && relY >= 16;
                drawTriangleDown(x + 8, y + 26, 5, hoverDown ? 0xffffff80 : 0xffe0e0e0);
            }
            boolean hoverPlay = inIcon && relX >= 16;
            drawTriangleRight(x + 20, y + 16, 7, hoverPlay ? 0xffffff80 : 0xffe0e0e0);
        } else {
            boolean hoverPlay = inIcon;
            drawTriangleRight(x + 12, y + 16, 8, hoverPlay ? 0xffffff80 : 0xffe0e0e0);
        }
    }

    private void drawTriangleRight(int tipBaseX, int centerY, int size, int color) {
        for (int i = 0; i < size; i++) {
            int half = size - 1 - i;
            drawRect(tipBaseX + i, centerY - half, tipBaseX + i + 1, centerY + half + 1, color);
        }
    }

    private void drawTriangleUp(int centerX, int tipY, int size, int color) {
        for (int i = 0; i < size; i++) {
            drawRect(centerX - i, tipY + i, centerX + i + 1, tipY + i + 1, color);
        }
    }

    private void drawTriangleDown(int centerX, int tipY, int size, int color) {
        for (int i = 0; i < size; i++) {
            drawRect(centerX - i, tipY - i, centerX + i + 1, tipY - i + 1, color);
        }
    }

    private void drawSignalBars(int x, int y, boolean pinging, boolean failed, long pingMs) {
        int barW = 2;
        int baseBottom = y + 9;
        if (failed) {
            // 5 dim bars + crisp red X
            for (int i = 0; i < 5; i++) {
                int h = 2 + i * 2;
                drawRect(x + i * 2, baseBottom - h, x + i * 2 + 1, baseBottom, 0xff4a4a4a);
            }
            for (int i = 0; i < 7; i++) {
                drawRect(x + 1 + i, y + 1 + i, x + 2 + i, y + 2 + i, 0xffff5555);
                drawRect(x + 7 - i, y + 1 + i, x + 8 - i, y + 2 + i, 0xffff5555);
            }
            return;
        }
        if (pinging) {
            int active = (ticksOpened / 4) % 5;
            for (int i = 0; i < 5; i++) {
                int h = 2 + i * 2;
                int bx = x + i * barW;
                int color = (i == active) ? 0xff70d6ff : 0xff505050;
                drawRect(bx, baseBottom - h, bx + 1, baseBottom, color);
            }
            return;
        }

        int bars;
        if (pingMs < 150L) bars = 5;
        else if (pingMs < 300L) bars = 4;
        else if (pingMs < 600L) bars = 3;
        else if (pingMs < 1000L) bars = 2;
        else bars = 1;

        int litColor = bars >= 4 ? 0xff55ff55 : (bars >= 2 ? 0xffffcc44 : 0xffff6666);
        for (int i = 0; i < 5; i++) {
            int h = 2 + i * 2;
            int bx = x + i * barW;
            drawRect(bx, baseBottom - h, bx + 1, baseBottom, i < bars ? litColor : 0xff4a4a4a);
        }
    }

    private void ensurePingStarted(ServerData data) {
        if (data.field_78841_f) return;
        data.field_78841_f = true;
        data.pingToServer = -2L;
        data.serverMOTD = "";
        data.populationInfo = "";
        ensurePingerPool();
        try {
            pingerPool.submit(() -> pingServer(data));
        } catch (RuntimeException ignored) {
            data.pingToServer = -1L;
        }
    }

    private static void pingServer(ServerData data) {
        long start = System.currentTimeMillis();
        try {
            queryServer(data);
            data.pingToServer = Math.max(0L, System.currentTimeMillis() - start);
        } catch (UnknownHostException e) {
            data.pingToServer = -1L;
            data.serverMOTD = EnumChatFormatting.DARK_RED + OptionsScreen.tr("fish.multiplayer.unknown_host", "Can't resolve hostname");
        } catch (SocketTimeoutException e) {
            data.pingToServer = -1L;
            data.serverMOTD = EnumChatFormatting.DARK_RED + OptionsScreen.tr("fish.multiplayer.cant_connect", "Can't connect to server");
        } catch (Exception e) {
            data.pingToServer = -1L;
            data.serverMOTD = EnumChatFormatting.DARK_RED + OptionsScreen.tr("fish.multiplayer.cant_connect", "Can't connect to server");
        }
    }

    private static void queryServer(ServerData data) throws IOException {
        ServerAddress addr = ServerAddress.func_78860_a(data.serverIP);
        try (Socket socket = new Socket()) {
            socket.setSoTimeout(3000);
            socket.setTcpNoDelay(true);
            socket.setTrafficClass(18);
            socket.connect(new InetSocketAddress(addr.getIP(), addr.getPort()), 3000);

            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());

            Packet254ServerPing ping = new Packet254ServerPing(PROTOCOL_VERSION, addr.getIP(), addr.getPort());
            out.writeByte(ping.getPacketId());
            ping.writePacketData(out);

            if (in.read() != 255) {
                throw new IOException("Bad message");
            }
            String raw = Packet.readString(in, 256);
            char[] chars = raw.toCharArray();
            for (int i = 0; i < chars.length; i++) {
                if (chars[i] != '\u00a7' && chars[i] != 0 && ChatAllowedCharacters.allowedCharacters.indexOf(chars[i]) < 0) {
                    chars[i] = '?';
                }
            }
            String reply = new String(chars);
            if (reply.startsWith("\u00a7") && reply.length() > 1) {
                String[] parts = reply.substring(1).split("\u0000");
                if (MathHelper.parseIntWithDefault(parts[0], 0) == 1 && parts.length >= 6) {
                    data.field_82821_f = MathHelper.parseIntWithDefault(parts[1], data.field_82821_f);
                    data.gameVersion = parts[2];
                    data.serverMOTD = parts[3];
                    int online = MathHelper.parseIntWithDefault(parts[4], 0);
                    int max = MathHelper.parseIntWithDefault(parts[5], 0);
                    data.populationInfo = (online >= 0 && max >= 0)
                            ? EnumChatFormatting.GRAY + "" + online + EnumChatFormatting.DARK_GRAY + "/" + EnumChatFormatting.GRAY + max
                            : EnumChatFormatting.DARK_GRAY + "???";
                } else {
                    data.gameVersion = "???";
                    data.serverMOTD = EnumChatFormatting.DARK_GRAY + "???";
                    data.field_82821_f = PROTOCOL_VERSION + 1;
                    data.populationInfo = EnumChatFormatting.DARK_GRAY + "???";
                }
            } else {
                String[] parts = reply.split("\u00a7");
                data.serverMOTD = parts.length > 0 ? parts[0] : "";
                int online = -1;
                int max = -1;
                try {
                    if (parts.length > 1) online = Integer.parseInt(parts[1]);
                    if (parts.length > 2) max = Integer.parseInt(parts[2]);
                } catch (NumberFormatException ignored) { }
                data.populationInfo = (online >= 0 && max >= 0)
                        ? EnumChatFormatting.GRAY + "" + online + EnumChatFormatting.DARK_GRAY + "/" + EnumChatFormatting.GRAY + max
                        : EnumChatFormatting.DARK_GRAY + "???";
                data.gameVersion = "1.3";
                data.field_82821_f = 77;
            }
        }
    }
}
