package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.FontRenderer;
import net.minecraft.Gui;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.Tessellator;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjglx.opengl.Display;

import java.util.List;

/**
 * Shared Minecraft 26.1-inspired Header/Body/Footer chrome, scrolling container,
 * scissor clipping, section headers, scrollbar, tooltip, and synchronized panorama
 * backdrop. Composed by Options screens so each screen can preserve its vanilla
 * superclass for mod compatibility.
 */
public final class ModernChrome extends Gui {
    public static final int HEADER_H = 33;
    public static final int FOOTER_H = 33;
    public static final int LIST_W = 310;
    public static final int HALF_W = 150;
    public static final int COL_GAP = 10;
    public static final int ROW_H = 25;
    public static final int SECTION_H = 22;
    public static final int SCROLLBAR_W = 6;

    public static final int TEXT_WHITE = 0xffffff;
    public static final int TEXT_MUTED = 0xa0a0a0;
    public static final int TEXT_HEADER = 0xe0e0e0;
    public static final int TEXT_WARN = 0xffd866;
    public static final int TEXT_ERROR = 0xff7b7b;

    public int width;
    public int height;
    public int left;
    public int listTop;
    public int listBottom;
    public int contentHeight;
    public double scrollY;
    public boolean draggingScroll;
    private int dragStartMouseY;
    private double dragStartScrollY;

    public void layout(int screenWidth, int screenHeight, int listWidth) {
        layoutPane(screenWidth, screenHeight, (screenWidth - listWidth) / 2,
                HEADER_H, Math.max(HEADER_H + 40, screenHeight - FOOTER_H));
    }

    void layoutPane(int screenWidth, int screenHeight, int left, int top, int bottom) {
        this.width = screenWidth;
        this.height = screenHeight;
        this.left = left;
        this.listTop = top;
        this.listBottom = bottom;
        clampScroll();
    }

    public void layout(int screenWidth, int screenHeight) {
        layout(screenWidth, screenHeight, LIST_W);
    }

    public int maxScroll() {
        return Math.max(0, contentHeight - (listBottom - listTop));
    }

    public void clampScroll() {
        int max = maxScroll();
        if (scrollY < 0) scrollY = 0;
        if (scrollY > max) scrollY = max;
    }

    public boolean isMouseInList(int mouseY) {
        return mouseY >= listTop && mouseY < listBottom;
    }

    public boolean handleMouseWheel() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && maxScroll() > 0) {
            scrollY -= Math.signum(wheel) * 20.0;
            clampScroll();
            return true;
        }
        return false;
    }

    public boolean startScrollbarDrag(int mouseX, int mouseY, int button, int listWidth) {
        if (button != 0 || maxScroll() <= 0) return false;
        int barX = left + listWidth + 6;
        if (mouseX >= barX - 2 && mouseX <= barX + SCROLLBAR_W + 2 && mouseY >= listTop && mouseY <= listBottom) {
            draggingScroll = true;
            dragStartMouseY = mouseY;
            dragStartScrollY = scrollY;
            return true;
        }
        return false;
    }

    public boolean startScrollbarDrag(int mouseX, int mouseY, int button) {
        return startScrollbarDrag(mouseX, mouseY, button, LIST_W);
    }

    public boolean dragScrollbar(int mouseY) {
        if (!draggingScroll || maxScroll() <= 0) return false;
        int viewH = listBottom - listTop;
        int thumbH = Math.max(24, (int) ((long) viewH * viewH / Math.max(1, contentHeight)));
        int trackH = Math.max(1, viewH - thumbH);
        scrollY = dragStartScrollY + (double) (mouseY - dragStartMouseY) * maxScroll() / trackH;
        clampScroll();
        return true;
    }

    public void releaseScrollbar() {
        draggingScroll = false;
    }

    public boolean handleScrollKeys(int keyCode) {
        if (maxScroll() <= 0) return false;
        if (keyCode == Keyboard.KEY_DOWN) {
            scrollY += ROW_H;
            clampScroll();
            return true;
        }
        if (keyCode == Keyboard.KEY_UP) {
            scrollY -= ROW_H;
            clampScroll();
            return true;
        }
        if (keyCode == Keyboard.KEY_NEXT) {
            scrollY += Math.max(ROW_H, (listBottom - listTop) - ROW_H);
            clampScroll();
            return true;
        }
        if (keyCode == Keyboard.KEY_PRIOR) {
            scrollY -= Math.max(ROW_H, (listBottom - listTop) - ROW_H);
            clampScroll();
            return true;
        }
        return false;
    }

    public void drawBackdrop(GuiScreen screen, Minecraft mc, int mouseX, int mouseY, float partialTick) {
        if (mc.theWorld != null) {
            drawRect(0, 0, width, listTop, 0x70000000);
            drawRect(0, listTop, width, listBottom, 0x8c000000);
            drawRect(0, listBottom, width, height, 0x70000000);
        } else if (PanoramaBridge.Holder.render(mc, width, height, mouseX, mouseY, partialTick)) {
            drawRect(0, 0, width, listTop, 0x55000000);
            drawRect(0, listTop, width, listBottom, 0x7a000000);
            drawRect(0, listBottom, width, height, 0x55000000);
        } else {
            screen.drawDefaultBackground();
            drawRect(0, listTop, width, listBottom, 0x66000000);
        }
        ScreenHooks.background(screen);
    }

    public void drawHeaderAndFooterChrome() {
        drawGradientRect(0, listTop, width, listTop + 4, 0x66000000, 0x00000000);
        drawGradientRect(0, listBottom - 4, width, listBottom, 0x00000000, 0x66000000);

        drawRect(0, listTop - 2, width, listTop - 1, 0xaa000000);
        drawRect(0, listTop - 1, width, listTop, 0x38ffffff);

        drawRect(0, listBottom, width, listBottom + 1, 0x38ffffff);
        drawRect(0, listBottom + 1, width, listBottom + 2, 0xaa000000);
    }

    public void drawTitle(FontRenderer font, String title) {
        drawCenteredString(font, title, width / 2, 12, TEXT_WHITE);
    }

    public void drawSectionHeader(FontRenderer font, String title, int y, int listWidth) {
        int textY = y + 7;
        int titleW = font.getStringWidth(title);
        int center = width / 2;
        int lineY = textY + 4;
        int leftLineEnd = center - titleW / 2 - 8;
        int rightLineStart = center + titleW / 2 + 8;
        if (leftLineEnd > left) {
            drawRect(left, lineY, leftLineEnd, lineY + 1, 0x33ffffff);
        }
        if (rightLineStart < left + listWidth) {
            drawRect(rightLineStart, lineY, left + listWidth, lineY + 1, 0x33ffffff);
        }
        drawCenteredString(font, title, center, textY, TEXT_HEADER);
    }

    public void drawSectionHeader(FontRenderer font, String title, int y) {
        drawSectionHeader(font, title, y, LIST_W);
    }

    static void drawIconQuad(int x, int y, int w, int h) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorOpaque_I(0xffffff);
        t.addVertexWithUV(x, y + h, 0.0, 0.0, 1.0);
        t.addVertexWithUV(x + w, y + h, 0.0, 1.0, 1.0);
        t.addVertexWithUV(x + w, y, 0.0, 1.0, 0.0);
        t.addVertexWithUV(x, y, 0.0, 0.0, 0.0);
        t.draw();
    }

    public void drawRowHighlight(int x, int y, int w, int h, boolean selected) {
        drawRect(x, y, x + w, y + h, selected ? 0xffffffff : 0xff808080);
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, 0xff000000);
    }

    public void drawScrollbar(int mouseX, int mouseY, int listWidth) {
        int max = maxScroll();
        if (max <= 0) return;

        int barX = left + listWidth + 6;
        int viewH = listBottom - listTop;
        int thumbH = Math.max(24, (int) ((long) viewH * viewH / Math.max(1, contentHeight)));
        int trackH = Math.max(1, viewH - thumbH);
        int thumbY = listTop + (int) Math.round(scrollY / max * trackH);

        boolean hover = draggingScroll || (mouseX >= barX - 2 && mouseX <= barX + SCROLLBAR_W + 2
                && mouseY >= thumbY && mouseY <= thumbY + thumbH);

        drawRect(barX, listTop, barX + SCROLLBAR_W, listBottom, 0x80000000);
        drawRect(barX, thumbY, barX + SCROLLBAR_W, thumbY + thumbH, hover ? 0xffa8a8a8 : 0xff808080);
        drawRect(barX, thumbY, barX + SCROLLBAR_W - 1, thumbY + thumbH - 1, hover ? 0xffdcdcdc : 0xffc0c0c0);
    }

    public void drawScrollbar(int mouseX, int mouseY) {
        drawScrollbar(mouseX, mouseY, LIST_W);
    }

    public void drawTooltip(FontRenderer font, String text, int mouseX, int mouseY) {
        if (text == null || text.isEmpty()) return;
        @SuppressWarnings("unchecked")
        List<String> lines = font.listFormattedStringToWidth(text, 200);
        if (lines.isEmpty()) return;

        int maxW = 0;
        for (String line : lines) {
            maxW = Math.max(maxW, font.getStringWidth(line));
        }
        int boxW = maxW + 8;
        int boxH = lines.size() * 10 + 6;
        int x = mouseX + 12;
        int y = mouseY - 12;
        if (x + boxW > width - 6) x = Math.max(6, mouseX - boxW - 10);
        if (y + boxH > height - 6) y = height - boxH - 6;
        if (y < 6) y = 6;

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
            drawString(font, lines.get(i), x + 4, y + 4 + i * 10, TEXT_WHITE);
        }
    }

    public void beginScissor(int x, int y, int w, int h) {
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

    public void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    public static String fit(FontRenderer font, String text, int maxW) {
        if (text == null) return "";
        return font.getStringWidth(text) <= maxW ? text : font.trimStringToWidth(text, Math.max(0, maxW - 10)) + "...";
    }

    public static boolean isHovered(GuiButton button, int buttonWidth, int buttonHeight, int mouseX, int mouseY) {
        return button.drawButton && mouseX >= button.xPosition && mouseY >= button.yPosition
                && mouseX < button.xPosition + buttonWidth && mouseY < button.yPosition + buttonHeight;
    }

    public int footerButtonY() {
        return listBottom + (FOOTER_H - 20) / 2;
    }
}
