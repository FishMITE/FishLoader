package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.GuiButton;
import net.minecraft.GuiConfirmOpenLink;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.I18n;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.ModListModel.Entry;

import static org.moddedmite.fishloader.builtin.highway.game.menu.ui.ModernChrome.*;

@SuppressWarnings("unchecked")
public final class ModListScreen extends GuiScreen {
    private static final int ROW = 32;
    private static final int SORT = 1, BUILTINS = 2, HOME = 3, ISSUES = 4, CONFIG = 5, FOLDER = 6, DONE = 7;
    private final GuiScreen parent;
    private final ModListModel model = new ModListModel();
    private final ModIcons icons = new ModIcons();
    private final ModernChrome frame = new ModernChrome();
    private final ModernChrome list = new ModernChrome();
    private final ModernChrome details = new ModernChrome();
    private final List<Line> lines = new ArrayList<>();
    private record Line(String text, int color, ModListModel.FileInfo file) {
        Line(String text, int color) { this(text, color, null); }
    }

    private List<Entry> visible;
    private Entry selected;
    private GuiTextField search;
    private GuiButton sort, builtins, home, issues, config, folder;
    private int listWidth, detailWidth, divider;
    private boolean files;
    private String error;

    public ModListScreen(GuiScreen parent) {
        this.parent = parent;
    }

    private static String text(String name) {
        return I18n.getString("fish.mods." + name);
    }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        int total = Math.min(width - 16, 660);
        frame.layout(width, height, total);
        listWidth = total * 2 / 5 - 14;
        detailWidth = total - listWidth - 38;
        list.layoutPane(width, height, frame.left, frame.listTop + 30, frame.listBottom - 30);
        divider = list.left + listWidth + 16;
        details.layoutPane(width, height, divider + 10, frame.listTop + 6, list.listBottom);

        String query = search == null ? "" : search.getText();
        int searchY = frame.listTop + 6;
        search = new GuiTextField(fontRenderer, list.left + 1, searchY, listWidth - 46, 18);
        search.setMaxStringLength(96);
        search.setText(query);
        sort = button(SORT, list.left + listWidth - 40, searchY - 1, 40, "");
        int actions = frame.listBottom - 25;
        builtins = button(BUILTINS, list.left, actions, listWidth, "");
        int third = (detailWidth - 8) / 3;
        home = button(HOME, details.left, actions, third, text("homepage"));
        issues = button(ISSUES, details.left + third + 4, actions, third, text("issues"));
        config = button(CONFIG, details.left + (third + 4) * 2, actions, third, "");
        folder = button(FOLDER, width / 2 - 154, frame.footerButtonY(), 150, "");
        button(DONE, width / 2 + 4, frame.footerButtonY(), 150, I18n.getString("gui.done"));
        refresh(false);
    }

    private GuiButton button(int id, int x, int y, int w, String label) {
        var button = new GuiButton(id, x, y, w, 20, label);
        buttonList.add(button);
        return button;
    }

    private void refresh(boolean reveal) {
        visible = model.filter(search.getText());
        list.contentHeight = visible.size() * ROW;
        list.clampScroll();
        sort.displayString = switch (model.order) {
            case DEFAULT -> text("default");
            case ASCENDING -> "A-Z";
            case DESCENDING -> "Z-A";
        };
        builtins.enabled = search.getText().isBlank() && model.builtins != 0;
        builtins.displayString = (model.expanded || !search.getText().isBlank() ? "- " : "+ ")
                + text("builtins") + " (" + model.builtins + ")";
        if (selected == null || !visible.contains(selected)) select(visible.isEmpty() ? null : visible.getFirst());
        else updateDetails();
        if (reveal && selected != null) revealSelected();
    }

    private void revealSelected() {
        int y = visible.indexOf(selected) * ROW;
        int view = list.listBottom - list.listTop;
        if (y < list.scrollY) list.scrollY = y;
        if (y + ROW > list.scrollY + view) list.scrollY = y + ROW - view;
        list.clampScroll();
    }

    private void select(Entry entry) {
        selected = entry;
        files = false;
        error = null;
        details.scrollY = 0;
        updateDetails();
    }

    private void line(String value, int color) {
        for (String part : (List<String>) fontRenderer.listFormattedStringToWidth(value, detailWidth - 4))
            lines.add(new Line(part, color));
    }

    private void updateDetails() {
        lines.clear();
        home.enabled = selected != null && selected.link("homepage") != null;
        issues.enabled = selected != null && selected.link("issues") != null;
        config.enabled = false;
        config.displayString = text(files ? "back" : "config");
        folder.displayString = text(files ? "config_folder" : "mods_folder");
        if (selected == null) {
            details.contentHeight = 0;
            details.clampScroll();
            return;
        }
        var container = ModEvents.container(selected.id());
        var configs = selected.files();
        config.enabled = container.hasExtensionPoint(IConfigScreenFactory.class) || !configs.isEmpty();
        if (files) {
            for (var file : configs) {
                line(text("scope." + file.scope()), TEXT_HEADER);
                line(file.name(), TEXT_WHITE);
                if (file.active()) lines.add(new Line("[ " + text("edit") + " ]", 0x99ddff, file));
                else line(text("inactive"), TEXT_WARN);
                lines.add(new Line("", 0));
            }
        } else {
            line("ID  " + selected.id(), TEXT_MUTED);
            if (!selected.authors().isBlank()) line(text("authors") + "  " + selected.authors(), TEXT_HEADER);
            var metadata = selected.metadata();
            if (!metadata.getLicense().isEmpty())
                line(text("license") + "  " + String.join(", ", metadata.getLicense()), TEXT_HEADER);
            if (!metadata.getDescription().isBlank()) {
                lines.add(new Line("", 0));
                line(metadata.getDescription(), TEXT_WHITE);
            }
            var dependencies = selected.dependencies();
            if (!dependencies.isEmpty()) {
                lines.add(new Line("", 0));
                line(text("dependencies"), TEXT_HEADER);
                for (String dep : dependencies) line("- " + dep, TEXT_MUTED);
            }
        }
        details.contentHeight = 40 + lines.size() * 12;
        details.clampScroll();
    }

    @Override protected void actionPerformed(GuiButton button) {
        error = null;
        switch (button.id) {
            case SORT -> {
                var orders = ModListModel.Order.values();
                model.order = orders[(model.order.ordinal() + 1) % orders.length];
                refresh(true);
            }
            case BUILTINS -> {
                model.expanded = !model.expanded;
                refresh(true);
            }
            case DONE -> mc.displayGuiScreen(parent);
            case FOLDER -> open(null);
            case HOME, ISSUES -> mc.displayGuiScreen(new GuiConfirmOpenLink(this,
                    selected.link(button.id == HOME ? "homepage" : "issues").toASCIIString(), button.id, false));
            case CONFIG -> showConfig();
        }
    }

    private void showConfig() {
        if (!files) {
            try {
                var container = ModEvents.container(selected.id());
                var factory = container.getCustomExtension(IConfigScreenFactory.class);
                if (factory.isPresent()) {
                    var screen = Objects.requireNonNull(factory.get().createScreen(container, this));
                    mc.displayGuiScreen(screen);
                    return;
                }
            } catch (RuntimeException | LinkageError ex) {
                if (mc.currentScreen != this) mc.displayGuiScreen(this);
                report("config_failed", ex);
                return;
            }
        }
        if (!files) {
            var choices = selected.files();
            if (choices.size() == 1 && choices.getFirst().active()) {
                edit(choices.getFirst());
                return;
            }
        }
        files = !files;
        details.scrollY = 0;
        updateDetails();
    }

    private void edit(ModListModel.FileInfo file) {
        try {
            mc.displayGuiScreen(new ConfigurationScreen(this, file));
        } catch (RuntimeException ex) {
            report("config_failed", ex);
        }
    }

    @Override public void confirmClicked(boolean confirmed, int id) {
        mc.displayGuiScreen(this);
        if (confirmed && selected != null && (id == HOME || id == ISSUES)) {
            var link = selected.link(id == HOME ? "homepage" : "issues");
            if (link != null) open(link);
        }
    }

    private void open(URI link) {
        try {
            var path = link == null ? Files.createDirectories(Path.of(files ? "config" : "mods")).toAbsolutePath() : null;
            if (Desktop.isDesktopSupported()) {
                if (path != null) Desktop.getDesktop().open(path.toFile());
                else Desktop.getDesktop().browse(link);
            } else {
                // macOS launches with java.awt.headless=true on the first thread.
                String tool = System.getProperty("os.name").startsWith("Mac") ? "/usr/bin/open" : "xdg-open";
                new ProcessBuilder(tool, path != null ? path.toString() : link.toASCIIString()).start();
            }
        } catch (IOException | RuntimeException ex) {
            report("open_failed", ex);
        }
    }

    private void report(String key, Throwable failure) {
        error = text(key);
        System.getLogger("fish-highway").log(System.Logger.Level.WARNING, error, failure);
    }

    @Override public void updateScreen() {
        PanoramaBridge.Holder.tick(mc);
        search.updateCursorCounter();
    }

    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        icons.clear();
        list.releaseScrollbar();
        details.releaseScrollbar();
    }

    @Override protected void keyTyped(char c, int code) {
        error = null;
        if (code == Keyboard.KEY_ESCAPE) {
            if (files) showConfig();
            else if (!search.getText().isEmpty()) {
                search.setText("");
                refresh(true);
            } else mc.displayGuiScreen(parent);
        } else if (code == Keyboard.KEY_UP || code == Keyboard.KEY_DOWN) {
            if (visible.isEmpty()) return;
            int next = visible.indexOf(selected) + (code == Keyboard.KEY_UP ? -1 : 1);
            select(visible.get(Math.clamp(next, 0, visible.size() - 1)));
            revealSelected();
        } else if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
            if (search.isFocused()) search.setFocused(false);
            else if (config.enabled) showConfig();
        } else if (code == Keyboard.KEY_F && isCtrlKeyDown()) {
            search.setFocused(true);
        } else if (search.textboxKeyTyped(c, code)) {
            refresh(true);
        } else list.handleScrollKeys(code);
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int x = Mouse.getEventX() * width / Math.max(1, mc.displayWidth);
        (x < divider ? list : details).handleMouseWheel();
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        search.mouseClicked(x, y, button);
        if (list.startScrollbarDrag(x, y, button, listWidth)
                || details.startScrollbarDrag(x, y, button, detailWidth)) return;
        if (button == 0 && x >= list.left && x < list.left + listWidth && list.isMouseInList(y)) {
            int index = (y - list.listTop + (int) list.scrollY) / ROW;
            if (index < visible.size()) select(visible.get(index));
            return;
        }
        if (files && button == 0 && x >= details.left && x < details.left + detailWidth && details.isMouseInList(y)) {
            int offset = y - details.listTop + (int) details.scrollY - 40;
            if (offset >= 0 && offset / 12 < lines.size()) {
                var file = lines.get(offset / 12).file;
                if (file != null) edit(file);
            }
            return;
        }
        super.mouseClicked(x, y, button);
    }

    @Override protected void mouseClickMove(int x, int y, int button, long time) {
        list.dragScrollbar(y);
        details.dragScrollbar(y);
    }

    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        list.releaseScrollbar();
        details.releaseScrollbar();
        super.mouseMovedOrUp(x, y, button);
    }

    @Override public void drawScreen(int x, int y, float tick) {
        frame.drawBackdrop(this, mc, x, y, tick);
        frame.drawHeaderAndFooterChrome();
        frame.drawTitle(fontRenderer, error == null ? I18n.getStringParams("fish.mods.title", model.all.size()) : error);
        drawRect(divider, frame.listTop, divider + 1, frame.listBottom, 0x44ffffff);
        search.drawTextBox();
        if (search.getText().isEmpty() && !search.isFocused())
            drawString(fontRenderer, text("search"), list.left + 5, frame.listTop + 11, TEXT_MUTED);

        list.beginScissor(list.left, list.listTop, listWidth, list.listBottom - list.listTop);
        for (int i = (int) list.scrollY / ROW; i < visible.size(); i++) {
            int top = list.listTop + i * ROW - (int) list.scrollY;
            if (top >= list.listBottom) break;
            var entry = visible.get(i);
            boolean hover = x >= list.left && x < list.left + listWidth && y >= top && y < top + ROW;
            if (entry == selected || hover) list.drawRowHighlight(list.left, top, listWidth, ROW, entry == selected);
            drawEntry(entry, list.left + 4, top + 4, 24, listWidth - 8);
        }
        list.endScissor();
        list.drawScrollbar(x, y, listWidth);

        if (selected == null) {
            drawCenteredString(fontRenderer, text("empty"), details.left + detailWidth / 2, height / 2, TEXT_MUTED);
        } else {
            details.beginScissor(details.left, details.listTop, detailWidth, details.listBottom - details.listTop);
            int top = details.listTop - (int) details.scrollY;
            drawEntry(selected, details.left + 2, top + 2, 32, detailWidth - 4);
            top += 40;
            for (var line : lines) {
                if (top > details.listBottom) break;
                if (top + 12 > details.listTop) {
                    boolean hover = line.file != null && y >= top && y < top + 12 && x >= details.left && x < details.left + detailWidth;
                    drawString(fontRenderer, line.text, details.left + 2, top, hover ? TEXT_WARN : line.color);
                }
                top += 12;
            }
            details.endScissor();
            details.drawScrollbar(x, y, detailWidth);
        }
        super.drawScreen(x, y, tick);
    }

    private void drawEntry(Entry entry, int x, int y, int size, int space) {
        int inset = icons.draw(entry, x, y, size) ? size + 5 : 0;
        int w = space - inset;
        drawString(fontRenderer, fit(fontRenderer, entry.name(), w), x + inset, y + size / 2 - 10, TEXT_WHITE);
        drawString(fontRenderer, fit(fontRenderer, entry.version(), w), x + inset, y + size / 2 + 2, TEXT_MUTED);
    }
}
