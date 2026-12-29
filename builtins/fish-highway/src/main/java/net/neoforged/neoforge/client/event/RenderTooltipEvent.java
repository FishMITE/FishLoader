package net.neoforged.neoforge.client.event;

import java.util.List;
import net.minecraft.GuiContainer;
import net.minecraft.ItemStack;
import net.minecraft.Slot;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Rendering of container tooltips. Item and slot are nullable for text-only hints. */
public abstract class RenderTooltipEvent extends Event {
    private final GuiContainer screen;
    private final ItemStack stack;
    private final Slot slot;
    private final List<String> lines;
    private final boolean title;
    private final int x, y;

    private RenderTooltipEvent(GuiContainer screen, ItemStack stack, Slot slot, List<String> lines, boolean title, int x, int y) {
        this.screen = screen;
        this.stack = stack;
        this.slot = slot;
        this.lines = lines;
        this.title = title;
        this.x = x;
        this.y = y;
    }

    public GuiContainer getScreen() { return screen; }
    public ItemStack getItemStack() { return stack; }
    public Slot getSlot() { return slot; }
    public List<String> getLines() { return lines; }
    public boolean hasTitle() { return title; }
    public int getX() { return x; }
    public int getY() { return y; }

    /** Change the anchor before vanilla applies offsets and screen-edge constraints. */
    public static final class Pre extends RenderTooltipEvent implements ICancellableEvent {
        private int anchorX, anchorY;
        public Pre(GuiContainer screen, ItemStack stack, Slot slot, List<String> lines, boolean title, int x, int y) {
            super(screen, stack, slot, List.copyOf(lines), title, x, y);
            anchorX = x;
            anchorY = y;
        }
        @Override public int getX() { return anchorX; }
        @Override public int getY() { return anchorY; }
        public void setX(int x) { anchorX = x; }
        public void setY(int y) { anchorY = y; }
    }

    /** Final text origin and size in scaled pixels, excluding padding and border. */
    public abstract static class Positioned extends RenderTooltipEvent {
        private final int width, height;
        private Positioned(RenderTooltipEvent event, int x, int y, int width, int height) {
            super(event.screen, event.stack, event.slot, event.lines, event.title, x, y);
            this.width = width;
            this.height = height;
        }
        public int getWidth() { return width; }
        public int getHeight() { return height; }
    }

    public static final class Color extends Positioned {
        private int background, borderStart = 0x505000FF, borderEnd = 0x5028007F;
        public Color(Pre pre, int x, int y, int width, int height, int background) {
            super(pre, x, y, width, height);
            this.background = background;
        }
        public int getBackground() { return background; }
        public void setBackground(int color) { background = color; }
        public int getBorderStart() { return borderStart; }
        public void setBorderStart(int color) { borderStart = color; }
        public int getBorderEnd() { return borderEnd; }
        public void setBorderEnd(int color) { borderEnd = color; }
    }

    public static final class Post extends Positioned {
        public Post(Color color) {
            super(color, color.getX(), color.getY(), color.getWidth(), color.getHeight());
        }
    }
}
