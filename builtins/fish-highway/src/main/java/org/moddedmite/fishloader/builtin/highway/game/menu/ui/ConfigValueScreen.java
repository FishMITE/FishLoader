package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import org.moddedmite.fishloader.config.ConfigDraft;
import org.lwjgl.input.Keyboard;

import static org.moddedmite.fishloader.builtin.highway.game.menu.ui.ConfigurationScreen.*;
import static org.moddedmite.fishloader.builtin.highway.game.menu.ui.ModernChrome.*;

@SuppressWarnings({"unchecked", "deprecation"})
final class ConfigValueScreen extends GuiScreen {
    private final GuiScreen parent;
    private final ConfigDraft draft;
    private final ConfigDraft.Item item;
    private final String title;
    private final ModernChrome chrome = new ModernChrome();
    private final Deque<JsonArray> history = new ArrayDeque<>();
    private JsonArray list;
    private GuiTextField input;
    private GuiButton apply, remove, up, down, undo;
    private int selected = -1, w;
    private String error;
    private boolean dragging;

    private void slide(int x) {
        var range = item.bounds();
        var min = new java.math.BigDecimal(range.getMin().toString());
        var max = new java.math.BigDecimal(range.getMax().toString());
        var offset = java.math.BigDecimal.valueOf(Math.clamp(x - chrome.left, 0, w));
        var value = min.add(max.subtract(min).multiply(offset).divide(java.math.BigDecimal.valueOf(w),
                java.math.MathContext.DECIMAL128));
        input.setText(range.getClazz() == Double.class ? Double.toString(value.doubleValue())
                : value.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString());
        error = null;
    }

    ConfigValueScreen(GuiScreen parent, ConfigDraft draft, ConfigDraft.Item item, String title) {
        this.parent = parent;
        this.draft = draft;
        this.item = item;
        this.title = title;
        var current = draft.value(item);
        if (current.isJsonArray()) list = current.getAsJsonArray();
    }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        w = Math.min(width - 32, 360);
        chrome.layoutPane(width, height, (width - w) / 2, 36, height - 96);
        String value = input != null ? input.getText() : list == null ? display(draft.value(item)) : "";
        int y = list == null ? height / 2 : height - 89;
        input = new GuiTextField(fontRenderer, chrome.left + 1, y, w - (list == null ? 2 : 72), 18);
        input.setMaxStringLength(Math.max(32768, value.length()));
        input.setText(value);
        input.setFocused(true);
        if (list == null) input.setSelectionPos(0);
        if (list != null) {
            apply = button(2, chrome.left + w - 64, y - 1, 64, "");
            remove = button(3, chrome.left, y + 23, 72, tr("remove"));
            up = button(4, chrome.left + 76, y + 23, 54, tr("up"));
            down = button(5, chrome.left + 134, y + 23, 54, tr("down"));
            undo = button(6, chrome.left + w - 64, y + 23, 64, tr("undo"));
            updateControls();
        }
        button(0, width / 2 - 144, height - 26, 140, I18n.getString("gui.cancel"));
        button(1, width / 2 + 4, height - 26, 140, I18n.getString("gui.done"));
    }

    private GuiButton button(int id, int x, int y, int width, String label) {
        var button = new GuiButton(id, x, y, width, 20, label);
        buttonList.add(button);
        return button;
    }

    private void updateControls() {
        apply.displayString = tr(selected < 0 ? "add" : "replace");
        remove.enabled = selected >= 0;
        up.enabled = selected > 0;
        down.enabled = selected >= 0 && selected + 1 < list.size();
        undo.enabled = !history.isEmpty();
        chrome.contentHeight = list.size() * 20;
        chrome.clampScroll();
    }

    private void select(int index) {
        selected = index;
        input.setText(index < 0 ? "" : display(list.get(index)));
        input.setFocused(true);
        updateControls();
    }

    private void editElement() {
        JsonElement previous = selected < 0 ? null : list.get(selected);
        var next = item.parseElement(input.getText(), previous);
        history.push(list.deepCopy());
        if (selected < 0) {
            list.add(next);
            chrome.scrollY = Integer.MAX_VALUE;
        } else list.set(selected, next);
        select(-1);
    }

    private void act(int id) {
        error = null;
        try {
            switch (id) {
                case 0 -> mc.displayGuiScreen(parent);
                case 1 -> {
                    if (list == null) draft.set(item, item.parse(input.getText()));
                    else {
                        if (selected >= 0 ? !input.getText().equals(display(list.get(selected))) : !input.getText().isEmpty())
                            editElement();
                        draft.set(item, list);
                    }
                    mc.displayGuiScreen(parent);
                }
                case 2 -> editElement();
                case 3 -> {
                    history.push(list.deepCopy());
                    list.remove(selected);
                    select(-1);
                }
                case 4, 5 -> {
                    history.push(list.deepCopy());
                    int to = selected + (id == 4 ? -1 : 1);
                    var old = list.set(to, list.get(selected));
                    list.set(selected, old);
                    select(to);
                    chrome.scrollY = Math.clamp(chrome.scrollY, (to + 1) * 20 - (chrome.listBottom - chrome.listTop), to * 20);
                }
                case 6 -> {
                    if (!history.isEmpty()) { list = history.pop(); select(-1); }
                }
            }
        } catch (RuntimeException ex) {
            error = tr("invalid") + "  " + (item.range == null ? item.path : item.range);
            input.setFocused(true);
            input.setCursorPositionEnd();
            input.setSelectionPos(0);
        }
    }

    @Override protected void actionPerformed(GuiButton button) { act(button.id); }

    @Override protected void keyTyped(char c, int code) {
        if (code == Keyboard.KEY_ESCAPE) act(0);
        else if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) act(list == null ? 1 : 2);
        else if (list != null && isCtrlKeyDown() && code == Keyboard.KEY_Z) act(6);
        else if (input.textboxKeyTyped(c, code)) error = null;
        else if (list != null) chrome.handleScrollKeys(code);
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        if (list == null && item.bounds() != null && button == 0 && x >= chrome.left && x <= chrome.left + w
                && y >= height / 2 + 23 && y <= height / 2 + 35) {
            dragging = true;
            slide(x);
            return;
        }
        if (list != null && chrome.startScrollbarDrag(x, y, button, w)) return;
        if (list != null && button == 0 && chrome.isMouseInList(y) && x >= chrome.left && x < chrome.left + w) {
            int index = (y - chrome.listTop + (int) chrome.scrollY) / 20;
            select(index < list.size() && index != selected ? index : -1);
            return;
        }
        input.mouseClicked(x, y, button);
        super.mouseClicked(x, y, button);
    }

    @Override public void updateScreen() { PanoramaBridge.Holder.tick(mc); input.updateCursorCounter(); }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); chrome.releaseScrollbar(); }
    @Override public void handleMouseInput() { super.handleMouseInput(); if (list != null) chrome.handleMouseWheel(); }
    @Override protected void mouseClickMove(int x, int y, int button, long time) { if (dragging) slide(x); else chrome.dragScrollbar(y); }
    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        dragging = false;
        chrome.releaseScrollbar();
        super.mouseMovedOrUp(x, y, button);
    }

    @Override public void drawScreen(int x, int y, float tick) {
        chrome.drawBackdrop(this, mc, x, y, tick);
        chrome.drawTitle(fontRenderer, fit(fontRenderer, title, w));
        if (list != null) {
            chrome.drawHeaderAndFooterChrome();
            chrome.beginScissor(chrome.left, chrome.listTop, w, chrome.listBottom - chrome.listTop);
            if (list.isEmpty()) drawCenteredString(fontRenderer, tr("emptyList"), width / 2, chrome.listTop + 12, TEXT_MUTED);
            for (int i = (int) chrome.scrollY / 20; i < list.size(); i++) {
                int top = chrome.listTop + i * 20 - (int) chrome.scrollY;
                if (top >= chrome.listBottom) break;
                if (selected == i || x >= chrome.left && x < chrome.left + w && y >= top && y < top + 20)
                    chrome.drawRowHighlight(chrome.left, top, w, 20, selected == i);
                drawString(fontRenderer, fit(fontRenderer, (i + 1) + ".  " + display(list.get(i)), w - 10),
                        chrome.left + 5, top + 6, TEXT_WHITE);
            }
            chrome.endScissor();
            chrome.drawScrollbar(x, y, w);
        } else {
            drawCenteredString(fontRenderer, fit(fontRenderer, item.path, w), width / 2, height / 2 - 32, TEXT_HEADER);
            if (item.range != null) drawCenteredString(fontRenderer, tr("range") + "  " + item.range,
                    width / 2, height / 2 - 17, TEXT_MUTED);
        }
        if (list == null && item.bounds() != null) {
            var bounds = item.bounds();
            int top = height / 2 + 28;
            drawRect(chrome.left, top, chrome.left + w, top + 2, TEXT_MUTED);
            try {
                var min = new java.math.BigDecimal(bounds.getMin().toString());
                var span = new java.math.BigDecimal(bounds.getMax().toString()).subtract(min);
                double number = Double.parseDouble(input.getText());
                if (!Double.isFinite(number)) throw new NumberFormatException();
                var offset = java.math.BigDecimal.valueOf(number).subtract(min).max(java.math.BigDecimal.ZERO).min(span);
                int dx = span.signum() == 0 ? 0 : offset.multiply(java.math.BigDecimal.valueOf(w - 6))
                        .divide(span, 0, java.math.RoundingMode.HALF_UP).intValue();
                drawRect(chrome.left + dx, top - 4, chrome.left + dx + 6, top + 6, TEXT_WHITE);
            } catch (NumberFormatException ignored) { /* incomplete text input */ }
        }
        input.drawTextBox();
        if (error != null) drawCenteredString(fontRenderer, fit(fontRenderer, error, w), width / 2, height - 40, TEXT_ERROR);
        super.drawScreen(x, y, tick);
    }
}
