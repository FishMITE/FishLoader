package org.moddedmite.fishloader.builtin.highway.game.client.advancements;

import java.util.*;
import java.util.function.*;
import net.minecraft.*;
import org.lwjgl.opengl.GL11;
import org.lwjglx.opengl.Display;
import net.minecraft.advancements.AdvancementType;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import org.moddedmite.fishloader.builtin.highway.game.client.advancements.AdvancementTab.Node;

/** A 252 by 140 logical-pixel window. Node positions denote the origins of 28 by 27 cells. */
public final class AdvancementsScreen extends Gui {
    public static final int WIDTH = 252, HEIGHT = 140;
    private static final int W = 234, H = 113, PER_PAGE = 26;
    private final Minecraft mc;
    private final FontRenderer font;
    private final int width, height, left, top;
    private final Predicate<Achievement> unlocked, available;
    private final Function<Achievement,String> takenBy;
    private List<AdvancementTab> tabs;
    private AdvancementSync progress;
    private int visibilityRevision;
    private final AdvancementSprites sprites;
    private final String heading;
    private final boolean chinese;
    private float fade;
    private final RenderItem items = new RenderItem();
    private final Map<Node,Integer> counts = new IdentityHashMap<>();
    private final Map<Integer,Pan> positions = new HashMap<>();
    private int selected, lastX, lastY;
    private boolean dragging;
    private Node hover;

    public AdvancementsScreen(Minecraft mc, FontRenderer font, int width, int height, Predicate<Achievement> unlocked,
                              Predicate<Achievement> available, Function<Achievement,String> takenBy) {
        this.mc = mc;
        chinese = mc != null && mc.gameSettings.language.startsWith("zh");
        refreshTabs();
        sprites = new AdvancementSprites(mc);
        String title = I18n.getString("gui.advancements");
        heading = title.equals("gui.advancements") ? (chinese ? "进度" : "Advancements") : title;
        this.font = font;
        this.width = width;
        this.height = height;
        this.unlocked = unlocked;
        this.available = available;
        this.takenBy = takenBy;
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
    }

    private static final class Pan {
        int x, y;
        final int extentX, extentY;

        Pan(AdvancementTab tab) {
            extentX = tab.nodes().stream().mapToInt(Node::x).max().orElseThrow() + 28;
            extentY = tab.nodes().stream().mapToInt(Node::y).max().orElseThrow() + 27;
            x = W / 2 - extentX / 2;
            y = H / 2 - extentY / 2;
        }

        void move(int dx, int dy) {
            if (extentX > W) x = Math.clamp(x + dx, W - extentX, 0);
            if (extentY > H) y = Math.clamp(y + dy, H - extentY, 0);
        }
    }

    public int footerY() {
        return tabs.size() - first() > 8 ? Math.max(height - 26, top + HEIGHT + 29) : height - 26;
    }

    public boolean tick() {
        fade = Math.clamp(fade + (hover == null ? -0.12f : 0.06f), 0f, 0.3f);
        return refreshTabs();
    }

    private boolean refreshTabs() {
        var sync = mc != null && mc.getNetHandler() instanceof AdvancementSync.Connection connection
                ? connection.highway$advancements() : null;
        int revision = sync == null ? 0 : sync.visibilityRevision();
        if (tabs != null && sync == progress && visibilityRevision == revision) return false;
        progress = sync;
        visibilityRevision = revision;
        var next = AdvancementTab.create(chinese, sync);
        if (tabs != null) {
            var root = tabs.get(selected).focus();
            var old = new HashMap<>(positions);
            positions.clear();
            selected = 0;
            for (int i = 0; i < next.size(); i++) {
                var node = next.get(i).focus();
                if (node.legacy() != null && old.containsKey(i)) positions.put(i, old.get(i));
                if (node.legacy() == root.legacy() && Objects.equals(node.id(), root.id())) selected = i;
            }
            hover = null;
            dragging = false;
            fade = 0;
        }
        tabs = next;
        return true;
    }

    private Pan pan() { return positions.computeIfAbsent(selected, i -> new Pan(tabs.get(i))); }
    public boolean nativePage() { return tabs.get(selected).focus().legacy() != null; }
    private int first() { return selected / PER_PAGE * PER_PAGE; }
    private boolean done(Node node) { return counts.get(node) == node.total(); }

    private record TabBox(int x, int y, int w, int h, int iconX, int iconY) {
        boolean hit(int mx, int my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }
    private TabBox box(int i) {
        if (i < 8) return new TabBox(left + i * 32, top - 28, 28, 32, 6, 9);
        if (i < 16) return new TabBox(left + (i - 8) * 32, top + 136, 28, 32, 6, 6);
        if (i < 21) return new TabBox(left - 28, top + (i - 16) * 28, 32, 28, 10, 5);
        return new TabBox(left + 248, top + (i - 21) * 28, 32, 28, 6, 5);
    }

    private int tabAt(int x, int y) {
        if (tabs.size() > 1) for (int i = first(); i < Math.min(first() + PER_PAGE, tabs.size()); i++)
            if (box(i - first()).hit(x, y)) return i;
        return -1;
    }

    private boolean inside(int x, int y) {
        return x >= left + 9 && x < left + 9 + W && y >= top + 18 && y < top + 18 + H;
    }

    public boolean click(int x, int y) {
        dragging = false;
        int next = tabAt(x, y);
        if (tabs.size() > PER_PAGE && y >= top + 3 && y < top + 16) {
            if (x >= left + 200 && x < left + 214 && first() > 0) next = first() - PER_PAGE;
            if (x >= left + 232 && x < left + 246 && first() + PER_PAGE < tabs.size()) next = first() + PER_PAGE;
        }
        if (next >= 0) {
            if (selected != next) fade = 0;
            selected = next;
            hover = null;
            return true;
        }
        if (!inside(x, y)) return false;
        dragging = true;
        lastX = x;
        lastY = y;
        return true;
    }

    public void drag(int x, int y) {
        if (!dragging) return;
        pan().move(x - lastX, y - lastY);
        lastX = x;
        lastY = y;
    }

    public void scroll(int steps, boolean horizontal) {
        pan().move(horizontal ? steps * 16 : 0, horizontal ? 0 : steps * 16);
    }
    public void release() { dragging = false; }

    public void draw(int mx, int my) {
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        int ox = left + 9, oy = top + 18;
        var tab = tabs.get(selected);
        try {
            drawTree(tab, ox, oy, mx, my);
            sprites.window(left, top);
            if (tabs.size() > 1) {
                int end = Math.min(first() + PER_PAGE, tabs.size());
                for (int i = first(); i < end; i++) {
                    var b = box(i - first());
                    sprites.tab(i - first(), i == selected, b.x, b.y);
                }
                for (int i = first(); i < end; i++) {
                    var b = box(i - first());
                    icon(tabs.get(i).icon(), b.x + b.iconX, b.y + b.iconY);
                }
            }
            drawCenteredString(font, heading, width / 2, 12, 0xffffffff);
            font.drawString(font.trimStringToWidth(tab.title(), tabs.size() > PER_PAGE ? 188 : 232), left + 8, top + 6, 0xff404040);
            if (tabs.size() > PER_PAGE) {
                font.drawString("<", left + 204, top + 6, 0xff404040);
                font.drawString(Integer.toString(first() / PER_PAGE + 1), left + 219, top + 6, 0xff404040);
                font.drawString(">", left + 236, top + 6, 0xff404040);
            }
            if (fade > 0) drawRect(ox, oy, ox + W, oy + H, (int)(fade * 255) << 24);
        } finally {
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
    }

    private void drawTree(AdvancementTab tab, int ox, int oy, int mx, int my) {
        counts.clear();
        for (var n : tab.nodes()) counts.put(n, count(n));
        int px = ox + pan().x, py = oy + pan().y;
        hover = null;
        double sx = (double)(Display.isVulkan() ? Display.getWidth() : Display.getFramebufferWidth()) / width;
        double sy = (double)(Display.isVulkan() ? Display.getHeight() : Display.getFramebufferHeight()) / height;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int)(ox * sx), (int)((height - oy - H) * sy), (int)Math.ceil(W * sx), (int)Math.ceil(H * sy));
        try {
            sprites.background(tab, ox + pan().x % 16, oy + pan().y % 16);
            for (int stroke = 1; stroke >= 0; stroke--) for (var n : tab.nodes())
                for (var parent : n.parents()) if (counts.containsKey(parent)) edge(parent, n, px, py, stroke);
            for (var n : tab.nodes()) {
                int x = px + n.x(), y = py + n.y();
                if (x + 29 <= ox || x + 3 >= ox + W || y + 26 <= oy || y >= oy + H) continue;
                if (!dragging && inside(mx, my) && mx >= x && mx <= x + 26 && my >= y && my <= y + 26) hover = n;
                frame(n, x, y);
            }
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private static void edge(Node parent, Node child, int px, int py, int s) {
        int x = parent.x() + px + 13, y = parent.y() + py + 13;
        int tx = child.x() + px + 13, ty = child.y() + py + 13;
        int mid = x + 17;
        int c = s == 1 ? 0xff000000 : 0xffffffff;
        drawRect(Math.min(x, mid) - s, y - s, Math.max(x, mid) + s + 1, y + s + 1, c);
        drawRect(mid - s, Math.min(y, ty) - s, mid + s + 1, Math.max(y, ty) + s + 1, c);
        drawRect(Math.min(mid, tx) - s, ty - s, Math.max(mid, tx) + s + 1, ty + s + 1, c);
    }

    private void icon(ItemStack stack, int x, int y) {
        if (stack == null) return;
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RenderHelper.enableGUIStandardItemLighting();
        try {
            items.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), stack, x, y);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1, 1, 1, 1);
        }
    }

    private void frame(Node n, int x, int y) {
        sprites.frame(x + 3, y, done(n), n.frame());
        icon(n.icon(), x + 8, y + 5);
    }

    public void drawTooltip(int mx, int my) {
        int i = tabAt(mx, my);
        if (i < 0 && hover == null) return;
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        try {
            if (i < 0) tooltip(hover);
            else {
                String text = font.trimStringToWidth(tabs.get(i).title(), width - 24);
                int w = font.getStringWidth(text);
                int x = mx + 12 + w + 4 > width ? Math.max(4, mx - 12 - w) : mx + 12;
                int y = Math.clamp(my - 12, 4, height - 13);
                drawRect(x - 3, y - 4, x + w + 3, y + 12, 0xf0100010);
                drawRect(x - 4, y - 3, x - 3, y + 11, 0xf0100010);
                drawRect(x + w + 3, y - 3, x + w + 4, y + 11, 0xf0100010);
                drawRect(x - 3, y - 3, x + w + 3, y - 2, 0xff5000a0);
                drawRect(x - 3, y + 10, x + w + 3, y + 11, 0xff280050);
                drawGradientRect(x - 3, y - 2, x - 2, y + 10, 0xff5000a0, 0xff280050);
                drawGradientRect(x + w + 2, y - 2, x + w + 3, y + 10, 0xff5000a0, 0xff280050);
                drawString(font, text, x, y, 0xffffffff);
            }
        } finally {
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
    }

    private int count(Node node) {
        if (node.legacy() != null && GuiAchievements.view_mode == GuiAchievements.view_mode_this_world)
            return unlocked.test(node.legacy()) ? node.total() : 0;
        return progress == null ? 0 : progress.count(node.id());
    }

    private boolean reachable(Node node) {
        if (node.parents().isEmpty()) return true;
        return node.parents().stream().anyMatch(parent -> count(parent) == parent.total() && reachable(parent));
    }

    private List<String> description(Node node) {
        var lines = new ArrayList<String>();
        if (node.legacy() != null && !done(node) && !reachable(node)) {
            for (var parent : node.parents()) {
                var target = parent;
                while (!reachable(target) && !target.parents().isEmpty()) target = target.parents().getFirst();
                if (count(target) != target.total()) {
                    String hint = I18n.getStringParams("gui.achievement.see", target.title());
                    if (hint.equals("gui.achievement.see")) hint = (chinese ? "前置进度 " : "Requires ") + target.title();
                    if (!lines.contains(hint)) lines.add(hint);
                }
            }
        } else {
            lines.add(node.description());
            if (node.legacy() != null && node.legacy() == AchievementList.buildBetterPickaxe) lines.add(chinese ? "解锁村庄" : "Unlocks villages");
        }
        if (done(node) && node.legacy() != null && GuiAchievements.view_mode == GuiAchievements.view_mode_this_world)
            lines.add(takenBy.apply(node.legacy()));
        return lines;
    }

    @SuppressWarnings("unchecked")
    private List<String> split(String text, int width) {
        return font.listFormattedStringToWidth(text, width);
    }

    private int longest(List<String> lines) {
        return lines.stream().mapToInt(font::getStringWidth).max().orElse(0);
    }

    private List<String> wrap(String text, int preferred, int limit) {
        List<String> best = List.of();
        int distance = Integer.MAX_VALUE;
        for (int offset : new int[]{0, 10, -10, 25, -25}) {
            var candidate = split(text, Math.min(preferred - offset, limit));
            int delta = Math.abs(longest(candidate) - preferred);
            if (delta < distance) {
                best = candidate;
                distance = delta;
                if (distance <= 10) break;
            }
        }
        return best;
    }

    private List<String> fit(List<String> text, int count, int width) {
        if (text.size() <= count) return text;
        if (count < 1) return List.of();
        var visible = new ArrayList<>(text.subList(0, count));
        visible.set(count - 1, font.trimStringToWidth(visible.getLast(), width - font.getStringWidth("...")) + "...");
        return visible;
    }

    private void tooltip(Node node) {
        int nx = left + 9 + pan().x + node.x(), ny = top + 18 + pan().y + node.y();
        int limit = Math.min(200, Math.max(width - nx, nx + 32) - 4);
        String progress = node.total() > 1 ? counts.get(node) + "/" + node.total() : "";
        int extra = progress.isEmpty() ? 0 : font.getStringWidth(node.total() + "/" + node.total()) + 8;
        var titles = split(node.title(), limit - 37 - extra);
        int preferred = 29 + Math.max(80, longest(titles)) + extra;
        var lines = new ArrayList<String>();
        for (String text : description(node)) {
            if (text != null && !text.isBlank()) lines.addAll(wrap(text, preferred, limit - 8));
        }
        int maxLines = (height - 31) / 9;
        titles = fit(titles, Math.max(1, maxLines - (lines.isEmpty() ? 0 : 1)), limit - 37 - extra);
        var bodyLines = fit(lines, maxLines - titles.size(), limit - 8);
        int w = Math.min(limit, Math.max(preferred, longest(bodyLines)) + 8);
        boolean reverse = nx + w + 26 >= width && nx + 32 - w >= 4;
        int x = reverse ? nx + 32 - w : nx;
        int bar = 17 + 9 * titles.size(), y = ny + (26 - bar) / 2;
        int body = bodyLines.isEmpty() ? 0 : 6 + 9 * bodyLines.size();
        boolean above = y + bar + body >= top + 18 + H;
        if (above && y - body < 4 && y + bar + body <= height - 4) above = false;
        int boxY = Math.clamp(above ? y - body : y, 4, Math.max(4, height - 4 - bar - body));
        y = above ? boxY + body : boxY;
        if (body > 0) sprites.box("title_box", x, boxY, w, bar + body, 0, w);
        int fill = (int)((long)w * counts.get(node) / node.total());
        if (fill < 2) fill = 0;
        if (fill > w - 2) fill = w;
        sprites.box("box_obtained", x, y, w, bar, 0, fill);
        sprites.box("box_unobtained", x, y, w, bar, fill, w);
        int color = node.frame() == AdvancementType.CHALLENGE ? 0xffaa00aa : 0xff55ff55;
        int textY = above ? boxY + 7 : y + bar;
        for (String line : bodyLines) {
            drawString(font, line, x + 5, textY, color);
            textY += 9;
        }
        for (int i = 0; i < titles.size(); i++)
            drawString(font, titles.get(i), x + (reverse ? 5 : 32), y + 9 + i * 9, 0xffffffff);
        if (!progress.isEmpty())
            drawString(font, progress, (reverse ? nx : x + w - 5) - font.getStringWidth(progress), y + 9, 0xffffffff);
        frame(node, nx, ny);
    }
}
