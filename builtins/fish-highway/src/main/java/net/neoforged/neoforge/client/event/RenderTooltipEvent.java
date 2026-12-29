package net.neoforged.neoforge.client.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.FontRenderer;
import net.minecraft.resources.Identifier;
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
    private final FontRenderer font;
    private final boolean title;
    private final int x, y;

    private RenderTooltipEvent(GuiContainer screen, ItemStack stack, Slot slot, List<String> lines,
                               boolean title, int x, int y, FontRenderer font) {
        this.font = Objects.requireNonNull(font);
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
    public List<String> getComponents() { return lines; }
    public FontRenderer getFont() { return font; }
    public int getScreenWidth() { return screen.width; }
    public int getScreenHeight() { return screen.height; }
    public boolean hasTitle() { return title; }
    public int getX() { return x; }
    public int getY() { return y; }

    /** Editable copy of R196 formatted strings, before measuring and wrapping. */
    public static final class GatherComponents extends Event implements ICancellableEvent {
        private final ItemStack stack;
        private final int width, height;
        private final List<String> elements;
        private int maxWidth;

        public GatherComponents(ItemStack stack, int width, int height, List<String> elements, int maxWidth) {
            this.stack = stack;
            this.width = width;
            this.height = height;
            this.elements = new ArrayList<>(elements);
            this.maxWidth = maxWidth;
        }

        public ItemStack getItemStack() { return stack; }
        public int getScreenWidth() { return width; }
        public int getScreenHeight() { return height; }
        public List<String> getTooltipElements() { return elements; }
        public int getMaxWidth() { return maxWidth; }
        public void setMaxWidth(int maxWidth) { this.maxWidth = maxWidth; }
    }

    /** Change the anchor before vanilla applies offsets and screen-edge constraints. */
    public static final class Pre extends RenderTooltipEvent implements ICancellableEvent {
        private int anchorX, anchorY;
        private FontRenderer selectedFont;
        public Pre(GuiContainer screen, ItemStack stack, Slot slot, List<String> lines,
                   boolean title, int x, int y, FontRenderer font) {
            super(screen, stack, slot, List.copyOf(lines), title, x, y, font);
            selectedFont = font;
            anchorX = x;
            anchorY = y;
        }
        @Override public FontRenderer getFont() { return selectedFont; }
        public void setFont(FontRenderer font) { selectedFont = Objects.requireNonNull(font); }
        @Override public int getX() { return anchorX; }
        @Override public int getY() { return anchorY; }
        public void setX(int x) { anchorX = x; }
        public void setY(int y) { anchorY = y; }
    }

    /** Final text origin and size in scaled pixels, excluding padding and border. */
    public abstract static class Positioned extends RenderTooltipEvent {
        private final int width, height;
        private Positioned(RenderTooltipEvent event, int x, int y, int width, int height) {
            super(event.screen, event.stack, event.slot, event.getComponents(), event.title, x, y, event.getFont());
            this.width = width;
            this.height = height;
        }
        public int getWidth() { return width; }
        public int getHeight() { return height; }
    }

    /** A null texture selects the native gradient background. */
    public static final class Texture extends Positioned {
        private final Identifier original;
        private Identifier texture;
        private final List<String> wrapped;
        public Texture(Pre pre, List<String> wrapped, int x, int y, int width, int height, @Nullable Identifier texture) {
            super(pre, x, y, width, height);
            this.wrapped = List.copyOf(wrapped);
            this.original = this.texture = texture;
        }
        @Override public List<String> getComponents() { return wrapped; }
        @Nullable public Identifier getOriginalTexture() { return original; }
        @Nullable public Identifier getTexture() { return texture; }
        public void setTexture(@Nullable Identifier texture) { this.texture = texture; }
    }

    public static final class Color extends Positioned {
        private int background, borderStart = 0x505000FF, borderEnd = 0x5028007F;
        public Color(Texture texture, int background) {
            super(texture, texture.getX(), texture.getY(), texture.getWidth(), texture.getHeight());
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
