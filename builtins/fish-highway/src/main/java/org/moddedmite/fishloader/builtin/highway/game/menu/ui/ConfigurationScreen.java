package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.neoforged.neoforge.common.ModConfigSpec.RestartType;
import org.moddedmite.fishloader.config.ConfigDraft;
import org.moddedmite.fishloader.config.ConfigDraft.Item;
import org.lwjgl.input.Keyboard;

import static org.moddedmite.fishloader.builtin.highway.game.menu.ui.ModernChrome.*;

@SuppressWarnings({"unchecked", "deprecation"})
final class ConfigurationScreen extends GuiScreen {
    private final GuiScreen parent;
    private final String name;
    private final ConfigDraft draft;
    private final ModernChrome chrome = new ModernChrome();
    private final List<Row> rows = new ArrayList<>();
    private record Row(String label, Item item, GuiButton value, GuiButton reset, String hint) {}
    private GuiTextField search;
    private String category = "";
    private final java.util.Map<Row,String> folders = new java.util.IdentityHashMap<>();

    private void navigate(String path) {
        category = path;
        search.setText("");
        chrome.scrollY = 0;
        rebuild();
    }

    private String up() {
        return category.substring(0, Math.max(0, category.lastIndexOf('.')));
    }
    private RestartType restart;
    private int w;
    private String error;
    private boolean discard;
    private RestartType saved;
    private final boolean serverFile;
    private java.util.concurrent.CompletableFuture<RestartType> saving;

    ConfigurationScreen(GuiScreen parent, ModListModel.FileInfo file) {
        this.parent = parent;
        name = file.name();
        serverFile = file.scope().equals("SERVER");
        draft = new ConfigDraft(file.registry(), file.spec());
    }

    static String tr(String key) { return I18n.getString("fish.config." + key); }
    static String display(JsonElement json) {
        return json.isJsonPrimitive() ? json.getAsString() : json.toString();
    }

    private String label(Item item) {
        if (item.translation != null) {
            String value = I18n.getString(item.translation);
            if (!value.equals(item.translation)) return value;
        }
        return item.entry.getName();
    }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
        w = Math.min(400, width - 32);
        chrome.layoutPane(width, height, (width - w) / 2, 52, height - 46);
        String query = search == null ? "" : search.getText();
        search = new GuiTextField(fontRenderer, chrome.left + 53, 24, w - 54, 18);
        search.setMaxStringLength(96);
        search.setText(query);
        rebuild();
    }

    private void rebuild() {
        buttonList.clear();
        int mid = width / 2;
        if (discard || saved != null) {
            if (discard) {
                buttonList.add(new GuiButton(4, mid - 148, height / 2 + 12, 144, 20, tr("discard")));
                buttonList.add(new GuiButton(5, mid + 4, height / 2 + 12, 144, 20, tr("keep")));
            } else buttonList.add(new GuiButton(4, mid - 75, height / 2 + 12, 150, 20, I18n.getString("gui.done")));
            return;
        }
        int y = height - 26;
        var undo = new GuiButton(0, mid - 154, y, 54, 20, tr("undo"));
        undo.enabled = draft.canUndo();
        buttonList.add(undo);
        buttonList.add(new GuiButton(1, mid - 96, y, 76, 20, tr(category.isEmpty() ? "resetAll" : "resetGroup")));
        buttonList.add(new GuiButton(2, mid - 16, y, 68, 20, I18n.getString("gui.cancel")));
        buttonList.add(new GuiButton(3, mid + 56, y, 98, 20, tr("save")));
        var back = new GuiButton(8, chrome.left, 23, 48, 20, tr("back"));
        back.enabled = !category.isEmpty() || !search.getText().isEmpty();
        buttonList.add(back);
        rows.clear();
        folders.clear();
        var seen = new java.util.LinkedHashSet<String>();
        String group = "";
        String filter = search.getText().strip().toLowerCase(Locale.ROOT);
        for (Item item : draft.items()) {
            String label = label(item);
            String title = translated(item.groupTranslation, item.group.isEmpty() ? name : item.group);
            String hint = translated(item.groupTranslation == null ? null : item.groupTranslation + ".tooltip", item.groupComment);
            if (!(title + " " + hint + " " + label + " " + item.path + " " + comment(item)).toLowerCase(Locale.ROOT).contains(filter)) continue;
            if (!filter.isEmpty() && !category.isEmpty() && !item.group.equals(category)
                    && !item.group.startsWith(category + ".")) continue;
            if (filter.isEmpty() && !item.group.equals(category)) {
                String prefix = category.isEmpty() ? "" : category + ".";
                if (!item.group.startsWith(prefix)) continue;
                int end = item.group.indexOf('.', prefix.length());
                var child = end < 0 ? item.group : item.group.substring(0, end);
                if (seen.add(child)) {
                    var folder = new Row(">  " + (child.equals(item.group) ? title : child.substring(prefix.length())),
                            null, null, null, child.equals(item.group) ? hint : child);
                    folders.put(folder, child);
                    rows.add(folder);
                }
                continue;
            }
            if (!filter.isEmpty() && !item.group.equals(group)) {
                group = item.group;
                rows.add(new Row(title, null, null, null, hint));
            }
            var json = draft.value(item);
            String value = json.isJsonArray() ? tr("list") + " (" + json.getAsJsonArray().size() + ")"
                    : item.entry.getDefaultValue() instanceof Boolean
                    ? I18n.getString(json.getAsBoolean() ? "options.on" : "options.off") : display(json);
            var control = new GuiButton(6, chrome.left + w - 148, 0, 98, 20, fit(fontRenderer, value, 90));
            var reset = new GuiButton(7, chrome.left + w - 46, 0, 46, 20, tr("reset"));
            reset.enabled = !json.toString().equals(item.defaults().toString());
            rows.add(new Row(label, item, control, reset, null));
        }
        chrome.contentHeight = rows.size() * ROW_H + 4;
        chrome.clampScroll();
        restart = draft.restart();
    }

    private static String translated(String key, String fallback) {
        if (key != null) {
            var text = I18n.getString(key);
            if (!key.equals(text)) return text;
        }
        return fallback == null ? "" : fallback;
    }

    private static String comment(Item item) {
        return translated(item.translation == null ? null : item.translation + ".tooltip", item.entry.getComment());
    }

    private String tooltip(Item item) {
        String tip = item.path;
        if (!comment(item).isBlank()) tip += "\n" + comment(item);
        if (item.range != null) tip += "\n" + tr("range") + "  " + item.range;
        tip += "\n" + tr("default") + "  " + fit(fontRenderer, display(item.defaults()), 150);
        if (item.restart != RestartType.NONE) tip += "\n" + tr(item.restart.name());
        return tip;
    }

    private void change(Row row, boolean reset) {
        error = null;
        var item = row.item;
        var current = draft.value(item);
        try {
            var editor = net.neoforged.neoforge.client.gui.IConfigScreenFactory.editor(item.definition());
            if (!reset && editor != null) {
                mc.displayGuiScreen(editor.create(this, current, value -> draft.set(item, value)));
                return;
            }
            if (reset) draft.set(item, item.defaults());
            else if (item.entry.getDefaultValue() instanceof Boolean) draft.set(item, new JsonPrimitive(!current.getAsBoolean()));
            else if (item.entry.getDefaultValue() instanceof Enum<?> choice) {
                var constants = choice.getDeclaringClass().getEnumConstants();
                int index = ((Enum<?>) item.entry.getCodec().read(current)).ordinal();
                for (int offset = 1; offset <= constants.length; offset++) {
                    var candidate = constants[(index + offset) % constants.length];
                    if (item.definition() == null || item.definition().getSpec().test(candidate)) {
                        draft.set(item, new JsonPrimitive(candidate.name()));
                        break;
                    }
                }
            } else {
                mc.displayGuiScreen(new ConfigValueScreen(this, draft, item, row.label));
                return;
            }
            rebuild();
        } catch (RuntimeException ex) {
            error = tr("invalid") + "  " + item.path;
        }
    }

    @Override protected void actionPerformed(GuiButton button) {
        error = null;
        switch (button.id) {
            case 0 -> draft.undo();
            case 1 -> draft.resetGroup(category);
            case 8 -> { navigate(search.getText().isEmpty() ? up() : category); return; }
            case 2 -> {
                if (!draft.dirty()) { mc.displayGuiScreen(parent); return; }
                discard = true;
            }
            case 3 -> {
                try {
                    if (serverFile) {
                        saving = draft.savePrivateWorld();
                        buttonList.clear();
                        return;
                    }
                    var result = draft.save();
                    if (result == RestartType.NONE) { mc.displayGuiScreen(parent); return; }
                    saved = result;
                } catch (IOException | RuntimeException ex) {
                    error = tr("failed") + "  " + ex.getMessage();
                    System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Saving " + name, ex);
                }
            }
            case 4 -> { mc.displayGuiScreen(parent); return; }
            case 5 -> discard = false;
        }
        rebuild();
    }

    @Override protected void keyTyped(char c, int code) {
        if (saving != null) return;
        if (code == Keyboard.KEY_ESCAPE) {
            if (discard) { discard = false; rebuild(); }
            else if (saved == null && !search.getText().isEmpty()) navigate(category);
            else if (saved == null && !category.isEmpty()) navigate(up());
            else if (saved != null || !draft.dirty()) mc.displayGuiScreen(parent);
            else { discard = true; rebuild(); }
        } else if (!discard && saved == null) {
            if (code == Keyboard.KEY_Z && isCtrlKeyDown()) { draft.undo(); error = null; rebuild(); }
            else if (code == Keyboard.KEY_F && isCtrlKeyDown()) search.setFocused(true);
            else if (search.textboxKeyTyped(c, code)) { chrome.scrollY = 0; rebuild(); }
            else chrome.handleScrollKeys(code);
        }
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        if (saving != null) return;
        if (!discard && saved == null) {
            search.mouseClicked(x, y, button);
            if (chrome.startScrollbarDrag(x, y, button, w)) return;
            if (button == 0 && chrome.isMouseInList(y)) {
                int offset = y - chrome.listTop - 2 + (int) chrome.scrollY;
                if (offset >= 0 && offset / ROW_H < rows.size() && offset % ROW_H < 20) {
                    var row = rows.get(offset / ROW_H);
                    if (folders.containsKey(row) && x >= chrome.left && x < chrome.left + w) navigate(folders.get(row));
                    else if (row.item != null) {
                        if (x >= row.value.xPosition && x < row.value.xPosition + 98) change(row, false);
                        else if (x >= row.reset.xPosition && x < row.reset.xPosition + 46 && row.reset.enabled) change(row, true);
                    }
                }
                return;
            }
        }
        super.mouseClicked(x, y, button);
    }

    @Override public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        search.updateCursorCounter();
        if (saving == null || !saving.isDone()) return;
        var complete = saving;
        saving = null;
        try {
            saved = complete.join();
            if (saved == RestartType.NONE) { mc.displayGuiScreen(parent); return; }
        } catch (java.util.concurrent.CompletionException failure) {
            error = tr("failed") + "  " + failure.getCause().getMessage();
        }
        rebuild();
    }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); chrome.releaseScrollbar(); }
    @Override public void handleMouseInput() { super.handleMouseInput(); if (!discard && saved == null) chrome.handleMouseWheel(); }
    @Override protected void mouseClickMove(int x, int y, int button, long time) { chrome.dragScrollbar(y); }
    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        chrome.releaseScrollbar();
        super.mouseMovedOrUp(x, y, button);
    }

    @Override public void drawScreen(int x, int y, float tick) {
        chrome.drawBackdrop(this, mc, x, y, tick);
        chrome.drawHeaderAndFooterChrome();
        drawCenteredString(fontRenderer, fit(fontRenderer, category.isEmpty() ? name : name + " > " + category.replace(".", " > "), w), width / 2, 8, TEXT_WHITE);
        if (discard || saved != null) {
            drawCenteredString(fontRenderer, discard ? tr("unsaved") : tr("saved"), width / 2, height / 2 - 22, TEXT_WHITE);
            if (saved != null) drawCenteredString(fontRenderer, tr(saved.name()), width / 2, height / 2 - 6, TEXT_WARN);
            super.drawScreen(x, y, tick);
            return;
        }
        if (saving != null) {
            drawCenteredString(fontRenderer, tr("save") + "...", width / 2, height / 2, TEXT_WHITE);
            return;
        }
        search.drawTextBox();
        if (search.getText().isEmpty() && !search.isFocused())
            drawString(fontRenderer, tr("search"), chrome.left + 57, 29, TEXT_MUTED);
        String tip = null;
        chrome.beginScissor(chrome.left, chrome.listTop, w, chrome.listBottom - chrome.listTop);
        if (rows.isEmpty()) drawCenteredString(fontRenderer, tr("empty"), width / 2, height / 2, TEXT_MUTED);
        int top = chrome.listTop + 2 - (int) chrome.scrollY;
        for (var row : rows) {
            if (top >= chrome.listBottom) break;
            if (top + 20 > chrome.listTop) {
                if (row.item == null) {
                    chrome.drawSectionHeader(fontRenderer, fit(fontRenderer, row.label, w - 12), top, w);
                    if (!row.hint.isBlank() && chrome.isMouseInList(y) && y >= top && y < top + 20
                            && x >= chrome.left && x < chrome.left + w) tip = row.hint;
                }
                else {
                    boolean dirty = draft.dirty(row.item);
                    drawString(fontRenderer, fit(fontRenderer, (dirty ? "* " : "") + row.label, w - 154),
                            chrome.left, top + 6, dirty ? TEXT_WARN : TEXT_WHITE);
                    row.value.yPosition = row.reset.yPosition = top;
                    row.value.drawButton(mc, x, y);
                    row.reset.drawButton(mc, x, y);
                    if (chrome.isMouseInList(y) && y >= top && y < top + 20 && x >= chrome.left && x < chrome.left + w)
                        tip = tooltip(row.item);
                }
            }
            top += ROW_H;
        }
        chrome.endScissor();
        chrome.drawScrollbar(x, y, w);
        String status = error != null ? error : restart != RestartType.NONE ? tr(restart.name())
                : draft.dirty() ? tr("modified") : "";
        drawCenteredString(fontRenderer, fit(fontRenderer, status, width - 12), width / 2, height - 40, error != null ? TEXT_ERROR : TEXT_WARN);
        super.drawScreen(x, y, tick);
        chrome.drawTooltip(fontRenderer, tip, x, y);
    }
}
