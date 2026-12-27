package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.ChatAllowedCharacters;
import net.minecraft.EnumGameType;
import net.minecraft.GuiButton;
import net.minecraft.GuiCreateFlatWorld;
import net.minecraft.GuiCreateWorld;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.minecraft.MITEConstant;
import net.minecraft.MathHelper;
import net.minecraft.StatList;
import net.minecraft.WorldInfo;
import net.minecraft.WorldSettings;
import net.minecraft.WorldType;
import org.lwjgl.input.Keyboard;

import java.io.FileWriter;
import java.util.Date;
import java.util.Random;

/**
 * Minecraft 26.1-aligned tabbed Create New World screen (Game / World / More)
 * with clean synchronized panorama backdrop and MITE 1.6.4 world creation rules.
 */
@SuppressWarnings("unchecked")
public final class CreateWorldScreen extends GuiCreateWorld {
    private static final int TAB_GAME = 0;
    private static final int TAB_WORLD = 1;
    private static final int TAB_MORE = 2;

    private static final int HEADER_H = 24;
    private static final int FOOTER_H = 36;
    private static final int GAME_COL_W = 210;
    private static final int WORLD_ROW_W = 310;
    private static final int TOGGLE_BTN_W = 44;

    private static final int ID_CREATE = 0;
    private static final int ID_CANCEL = 1;
    private static final int ID_GAME_MODE = 2;
    private static final int ID_ALLOW_COMMANDS = 4;
    private static final int ID_WORLD_TYPE = 6;
    private static final int ID_CUSTOMIZE = 7;
    private static final int ID_STRUCTURES = 8;
    private static final int ID_BONUS_CHEST = 9;

    private final GuiScreen parent;
    private final ModernChrome chrome = new ModernChrome();

    private int activeTab = TAB_GAME;

    private GuiTextField worldNameField;
    private GuiTextField seedField;
    private String worldNameText;
    private String folderName = "";
    private String seedText = "";

    private String gameMode = "survival";
    private boolean isHardcore;
    private boolean generateStructures = true;
    private boolean commandsAllowed;
    private boolean bonusItems;
    private boolean skillsEnabled;
    private int worldTypeId = 2; // MITE default: WorldType.LARGE_BIOMES
    private boolean createClicked;

    private int nameFieldX, nameFieldY;
    private int worldLeft, seedFieldY, structuresRowY, bonusRowY;

    private GuiButton createButton;
    private GuiButton cancelButton;
    private GuiButton gameModeButton;
    private GuiButton allowCommandsButton;
    private GuiButton worldTypeButton;
    private GuiButton customizeButton;
    private GuiButton structuresButton;
    private GuiButton bonusChestButton;

    private String modeDescLine1 = "";
    private String modeDescLine2 = "";

    public CreateWorldScreen(GuiScreen parent) {
        super(parent);
        this.parent = parent;
        this.worldNameText = I18n.getString("selectWorld.newWorld");
        this.generatorOptionsToUse = "";
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();

        chrome.width = width;
        chrome.height = height;
        chrome.left = (width - WORLD_ROW_W) / 2;
        chrome.listTop = HEADER_H;
        chrome.listBottom = Math.max(HEADER_H + 40, height - FOOTER_H);

        int cx = width / 2;
        int bodyTop = Math.max(HEADER_H + 28, height / 6 + 6);

        // Tab 0: Game (210px centered column, matching MC 26.1)
        nameFieldX = cx - GAME_COL_W / 2;
        nameFieldY = bodyTop + 12;
        worldNameField = new GuiTextField(fontRenderer, nameFieldX, nameFieldY, GAME_COL_W, 20);
        worldNameField.setMaxStringLength(32);
        worldNameField.setText(worldNameText);
        worldNameField.setFocused(activeTab == TAB_GAME);

        int gameBtnStartY = nameFieldY + 28;
        gameModeButton = new GuiButton(ID_GAME_MODE, nameFieldX, gameBtnStartY, GAME_COL_W, 20, "");
        allowCommandsButton = new GuiButton(ID_ALLOW_COMMANDS, nameFieldX, gameBtnStartY + 28, GAME_COL_W, 20, "");
        allowCommandsButton.enabled = false;

        // Tab 1: World (310px centered layout, matching MC 26.1)
        worldLeft = cx - WORLD_ROW_W / 2;
        int worldTop = bodyTop + 4;
        worldTypeButton = new GuiButton(ID_WORLD_TYPE, worldLeft, worldTop, 150, 20, "");
        worldTypeButton.enabled = false;
        customizeButton = new GuiButton(ID_CUSTOMIZE, worldLeft + 160, worldTop, 150, 20,
                I18n.getString("selectWorld.customizeType"));

        seedFieldY = worldTop + 40;
        seedField = new GuiTextField(fontRenderer, worldLeft, seedFieldY, WORLD_ROW_W, 20);
        seedField.setMaxStringLength(64);
        seedField.setText(seedText);
        seedField.setFocused(activeTab == TAB_WORLD);

        int toggleX = worldLeft + WORLD_ROW_W - TOGGLE_BTN_W;
        structuresRowY = seedFieldY + 30;
        bonusRowY = structuresRowY + 26;
        structuresButton = new GuiButton(ID_STRUCTURES, toggleX, structuresRowY, TOGGLE_BTN_W, 20, "");
        bonusChestButton = new GuiButton(ID_BONUS_CHEST, toggleX, bonusRowY, TOGGLE_BTN_W, 20, "");
        bonusChestButton.enabled = false;

        // Footer buttons
        int footerY = chrome.listBottom + (FOOTER_H - 20) / 2;
        createButton = new GuiButton(ID_CREATE, cx - 154, footerY, 150, 20, I18n.getString("selectWorld.create"));
        cancelButton = new GuiButton(ID_CANCEL, cx + 4, footerY, 150, 20, I18n.getString("gui.cancel"));

        buttonList.add(gameModeButton);
        buttonList.add(allowCommandsButton);
        buttonList.add(worldTypeButton);
        buttonList.add(customizeButton);
        buttonList.add(structuresButton);
        buttonList.add(bonusChestButton);
        buttonList.add(createButton);
        buttonList.add(cancelButton);

        makeUseableFolderName();
        updateButtonLabelsAndVisibility();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        if (worldNameField != null) worldNameField.updateCursorCounter();
        if (seedField != null) seedField.updateCursorCounter();
    }

    @Override
    public void func_82286_a(WorldInfo info) {
        if (info == null) return;
        worldNameText = I18n.getStringParams("selectWorld.newWorld.copyOf", info.getWorldName());
        seedText = String.valueOf(info.getSeed());
        worldTypeId = info.getTerrainType().getWorldTypeID();
        generatorOptionsToUse = info.getGeneratorOptions() == null ? "" : info.getGeneratorOptions();
        generateStructures = info.isMapFeaturesEnabled();
        commandsAllowed = info.areCommandsAllowed();
        skillsEnabled = info.areSkillsEnabled();
        if (info.isHardcoreModeEnabled()) {
            gameMode = "hardcore";
            isHardcore = true;
        } else if (info.getGameType().isSurvivalOrAdventure()) {
            gameMode = "survival";
            isHardcore = false;
        } else if (info.getGameType().isCreative()) {
            gameMode = "creative";
            isHardcore = false;
        }
    }

    private void makeUseableFolderName() {
        String raw = worldNameText == null ? "" : worldNameText.trim();
        for (char c : ChatAllowedCharacters.allowedCharactersArray) {
            raw = raw.replace(c, '_');
        }
        if (MathHelper.stringNullOrLengthZero(raw)) {
            raw = "World";
        }
        folderName = GuiCreateWorld.func_73913_a(mc.getSaveLoader(), raw);
    }

    private void updateButtonLabelsAndVisibility() {
        String on = I18n.getString("options.on");
        String off = I18n.getString("options.off");

        // Game tab
        String modeName = I18n.getString("selectWorld.gameMode." + gameMode);
        gameModeButton.displayString = stripColon(I18n.getString("selectWorld.gameMode")) + ": " + modeName;
        modeDescLine1 = I18n.getString("selectWorld.gameMode." + gameMode + ".line1");
        modeDescLine2 = I18n.getString("selectWorld.gameMode." + gameMode + ".line2");

        allowCommandsButton.displayString = stripColon(I18n.getString("selectWorld.allowCommands")) + ": "
                + (commandsAllowed && !isHardcore ? on : off);

        // World tab
        WorldType wt = WorldType.worldTypes[worldTypeId];
        String wtName = wt != null ? I18n.getString(wt.getTranslateName()) : "Default";
        worldTypeButton.displayString = stripColon(I18n.getString("selectWorld.mapType")) + ": " + wtName;
        customizeButton.enabled = wt == WorldType.FLAT;

        structuresButton.displayString = generateStructures ? on : off;
        bonusChestButton.displayString = (bonusItems && !isHardcore) ? on : off;

        // Visibility by active tab
        boolean onGame = activeTab == TAB_GAME;
        boolean onWorld = activeTab == TAB_WORLD;

        gameModeButton.drawButton = onGame;
        allowCommandsButton.drawButton = onGame;

        worldTypeButton.drawButton = onWorld;
        customizeButton.drawButton = onWorld;
        structuresButton.drawButton = onWorld;
        bonusChestButton.drawButton = onWorld;

        if (createButton != null) {
            createButton.enabled = worldNameText != null && !worldNameText.trim().isEmpty();
        }
    }

    private void switchTab(int tab) {
        if (tab < TAB_GAME || tab > TAB_MORE) return;
        activeTab = tab;
        if (worldNameField != null) worldNameField.setFocused(tab == TAB_GAME);
        if (seedField != null) seedField.setFocused(tab == TAB_WORLD);
        updateButtonLabelsAndVisibility();
    }

    private void createWorld() {
        if (createClicked) return;
        createClicked = true;
        mc.displayGuiScreen(null);

        long seed = (new Random()).nextLong();
        String seedInput = seedText == null ? "" : seedText.trim();
        if (!MathHelper.stringNullOrLengthZero(seedInput)) {
            try {
                long parsed = Long.parseLong(seedInput);
                if (parsed != 0L) {
                    seed = parsed;
                }
            } catch (NumberFormatException ex) {
                seed = seedInput.hashCode();
            }
        }

        EnumGameType gameType = EnumGameType.getByName(gameMode);
        WorldSettings settings = new WorldSettings(
                seed,
                gameType,
                generateStructures,
                isHardcore,
                WorldType.worldTypes[worldTypeId],
                skillsEnabled
        );
        settings.func_82750_a(generatorOptionsToUse);
        if (bonusItems && !isHardcore) {
            settings.enableBonusChest();
        }
        if (commandsAllowed && !isHardcore) {
            settings.enableCommands();
        }

        String trimmedName = worldNameText == null ? "" : worldNameText.trim();
        mc.launchIntegratedServer(folderName, trimmedName, settings);
        mc.statFileWriter.readStat(StatList.createWorldStat, 1);

        try (FileWriter writer = new FileWriter("MITE/world_seeds.txt", true)) {
            writer.append(trimmedName)
                    .append(": ")
                    .append(String.valueOf(settings.getSeed()))
                    .append(" (")
                    .append(String.valueOf(new Date()))
                    .append(")")
                    .append(MITEConstant.newline);
        } catch (Exception ignored) {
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
                createWorld();
                return;
            case ID_GAME_MODE:
                if ("survival".equals(gameMode)) {
                    gameMode = "hardcore";
                    isHardcore = true;
                    commandsAllowed = false;
                    bonusItems = false;
                } else {
                    gameMode = "survival";
                    isHardcore = false;
                }
                updateButtonLabelsAndVisibility();
                return;
            case ID_STRUCTURES:
                generateStructures = !generateStructures;
                updateButtonLabelsAndVisibility();
                return;
            case ID_CUSTOMIZE:
                mc.displayGuiScreen(new GuiCreateFlatWorld(this, generatorOptionsToUse));
                return;
            default:
                break;
        }
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            int next = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)
                    ? (activeTab + 2) % 3
                    : (activeTab + 1) % 3;
            switchTab(next);
            return;
        }

        if (activeTab == TAB_GAME && worldNameField != null && worldNameField.isFocused()) {
            if (worldNameField.textboxKeyTyped(c, keyCode)) {
                worldNameText = worldNameField.getText();
                makeUseableFolderName();
                updateButtonLabelsAndVisibility();
                return;
            }
        } else if (activeTab == TAB_WORLD && seedField != null && seedField.isFocused()) {
            if (seedField.textboxKeyTyped(c, keyCode)) {
                seedText = seedField.getText();
                return;
            }
        }

        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            if (createButton != null && createButton.enabled) {
                createWorld();
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;

        int clickedTab = hitTestTab(mouseX, mouseY);
        if (clickedTab >= 0) {
            switchTab(clickedTab);
            return;
        }
        if (activeTab == TAB_GAME && worldNameField != null) {
            worldNameField.mouseClicked(mouseX, mouseY, button);
        } else if (activeTab == TAB_WORLD && seedField != null) {
            seedField.mouseClicked(mouseX, mouseY, button);
        }

        for (int i = 0; i < buttonList.size(); i++) {
            GuiButton btn = (GuiButton) buttonList.get(i);
            if (btn.mousePressed(mc, mouseX, mouseY)) {
                btn.playClickedSound(mc.sndManager);
                actionPerformed(btn);
                return;
            }
        }
    }

    private int tabWidth() {
        return Math.min(130, Math.max(70, (width - 24) / 3));
    }

    private int hitTestTab(int mouseX, int mouseY) {
        int tabW = tabWidth();
        int barLeft = (width - tabW * 3) / 2;
        if (mouseY < 0 || mouseY > HEADER_H) return -1;
        if (mouseX < barLeft || mouseX >= barLeft + tabW * 3) return -1;
        return (mouseX - barLeft) / tabW;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        drawCleanBackdrop(mouseX, mouseY, partialTick);
        drawTabHeader(mouseX, mouseY);
        drawFooterChrome();

        if (activeTab == TAB_GAME) {
            drawGameTab();
        } else if (activeTab == TAB_WORLD) {
            drawWorldTab();
        }

        for (Object obj : buttonList) {
            ((GuiButton) obj).drawButton(mc, mouseX, mouseY);
        }

        String tooltip = resolveTooltip(mouseX, mouseY);
        if (tooltip != null) {
            chrome.drawTooltip(fontRenderer, tooltip, mouseX, mouseY);
        }
    }

    private void drawCleanBackdrop(int mouseX, int mouseY, float partialTick) {
        if (mc.theWorld != null) {
            drawRect(0, 0, width, height, 0x80000000);
        } else if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, HEADER_H, 0x30000000);
            drawRect(0, chrome.listBottom, width, height, 0x55000000);
        } else {
            drawDefaultBackground();
        }
    }

    private void drawTabHeader(int mouseX, int mouseY) {
        String[] labels = {
                I18n.getString("fish.create.tab.game"),
                I18n.getString("fish.create.tab.world"),
                I18n.getString("fish.create.tab.more")
        };
        int tabW = tabWidth();
        int barLeft = (width - tabW * 3) / 2;
        int activeLeft = barLeft + activeTab * tabW;
        int activeRight = activeLeft + tabW;

        // Horizontal header divider broken under the active tab
        if (activeLeft > 0) {
            drawRect(0, HEADER_H - 1, activeLeft, HEADER_H, 0x60ffffff);
            drawRect(0, HEADER_H, activeLeft, HEADER_H + 1, 0xaa000000);
        }
        if (activeRight < width) {
            drawRect(activeRight, HEADER_H - 1, width, HEADER_H, 0x60ffffff);
            drawRect(activeRight, HEADER_H, width, HEADER_H + 1, 0xaa000000);
        }

        for (int i = 0; i < 3; i++) {
            int tx = barLeft + i * tabW;
            boolean active = i == activeTab;
            boolean hover = mouseX >= tx && mouseX < tx + tabW && mouseY >= 0 && mouseY <= HEADER_H;

            if (active) {
                // Raised active tab connected to the body below
                drawRect(tx, 0, tx + tabW, HEADER_H + 1, 0x30000000);
                drawRect(tx, 0, tx + tabW, 1, 0x66ffffff);
                drawRect(tx, 0, tx + 1, HEADER_H, 0x66ffffff);
                drawRect(tx + tabW - 1, 0, tx + tabW, HEADER_H, 0x66ffffff);

                int textY = 7;
                drawCenteredString(fontRenderer, labels[i], tx + tabW / 2, textY, ModernChrome.TEXT_WHITE);
                int underlineW = Math.min(tabW - 16, fontRenderer.getStringWidth(labels[i]) + 4);
                int ux = tx + (tabW - underlineW) / 2;
                drawRect(ux, textY + 11, ux + underlineW, textY + 12, 0xffffffff);
            } else {
                int top = 4;
                int bg = hover ? 0x68000000 : 0x90000000;
                drawRect(tx + 1, top, tx + tabW - 1, HEADER_H - 1, bg);
                drawRect(tx + 1, top, tx + tabW - 1, top + 1, hover ? 0x88ffffff : 0x48ffffff);
                drawRect(tx + 1, top, tx + 2, HEADER_H - 1, 0x48ffffff);
                drawRect(tx + tabW - 2, top, tx + tabW - 1, HEADER_H - 1, 0x48ffffff);

                drawCenteredString(fontRenderer, labels[i], tx + tabW / 2, top + 6,
                        hover ? ModernChrome.TEXT_WHITE : 0xd0d0d0);
            }
        }
    }

    private void drawFooterChrome() {
        drawRect(0, chrome.listBottom, width, chrome.listBottom + 1, 0x38ffffff);
        drawRect(0, chrome.listBottom + 1, width, chrome.listBottom + 2, 0xaa000000);
    }

    private void drawGameTab() {
        drawString(fontRenderer, I18n.getString("selectWorld.enterName"),
                nameFieldX, nameFieldY - 12, ModernChrome.TEXT_WHITE);
        if (worldNameField != null) {
            worldNameField.drawTextBox();
        }
    }

    private void drawWorldTab() {
        drawString(fontRenderer, I18n.getString("selectWorld.enterSeed"),
                worldLeft, seedFieldY - 12, ModernChrome.TEXT_WHITE);
        if (seedField != null) {
            seedField.drawTextBox();
            if ((seedText == null || seedText.isEmpty()) && !seedField.isFocused()) {
                drawString(fontRenderer, I18n.getString("selectWorld.seedInfo"),
                        worldLeft + 5, seedFieldY + 6, 0x808080);
            }
        }

        drawString(fontRenderer, stripColon(I18n.getString("selectWorld.mapFeatures")),
                worldLeft, structuresRowY + 6, ModernChrome.TEXT_WHITE);
        drawString(fontRenderer, stripColon(I18n.getString("selectWorld.bonusItems")),
                worldLeft, bonusRowY + 6, ModernChrome.TEXT_WHITE);
    }

    private static String stripColon(String text) {
        if (text == null) return "";
        String trimmed = text.trim();
        if (trimmed.endsWith(":") || trimmed.endsWith("：")) {
            return trimmed.substring(0, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    private String resolveTooltip(int mouseX, int mouseY) {
        if (activeTab == TAB_GAME) {
            if (worldNameField != null
                    && mouseX >= nameFieldX && mouseX < nameFieldX + GAME_COL_W
                    && mouseY >= nameFieldY && mouseY < nameFieldY + 20) {
                return I18n.getString("selectWorld.resultFolder") + " " + folderName;
            }
            if (ModernChrome.isHovered(gameModeButton, GAME_COL_W, 20, mouseX, mouseY)) {
                if (modeDescLine1 != null && !modeDescLine1.isEmpty()) {
                    return (modeDescLine2 != null && !modeDescLine2.isEmpty())
                            ? modeDescLine1 + "\n" + modeDescLine2
                            : modeDescLine1;
                }
            }
            if (ModernChrome.isHovered(allowCommandsButton, GAME_COL_W, 20, mouseX, mouseY)) {
                return I18n.getString("fish.create.tip.commands_locked");
            }
        } else if (activeTab == TAB_WORLD) {
            if (ModernChrome.isHovered(worldTypeButton, 150, 20, mouseX, mouseY)) {
                return I18n.getString("fish.create.tip.world_type_locked");
            }
            if (ModernChrome.isHovered(structuresButton, TOGGLE_BTN_W, 20, mouseX, mouseY)) {
                return I18n.getString("selectWorld.mapFeatures.info");
            }
            if (ModernChrome.isHovered(bonusChestButton, TOGGLE_BTN_W, 20, mouseX, mouseY)) {
                return I18n.getString("fish.create.tip.bonus_locked");
            }
        }
        return null;
    }
}
