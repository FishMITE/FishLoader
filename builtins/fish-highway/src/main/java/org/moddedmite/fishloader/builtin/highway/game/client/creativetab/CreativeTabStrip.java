package org.moddedmite.fishloader.builtin.highway.game.client.creativetab;

import java.util.Arrays;
import java.util.stream.IntStream;

/** Positions are relative to the creative container, in scaled GUI pixels. */
public final class CreativeTabStrip {
    public static final int TAB_WIDTH = 25, TRACK = 4, WIDTH = TRACK + 2 + TAB_WIDTH;
    public static final int PITCH = 26, HEIGHT = 5 * PITCH;
    public static final int TOP = (136 - HEIGHT) / 2, BOTTOM = TOP + HEIGHT;
    public static final int NONE = -1;
    private final int[] tabs, positions;
    private final int limit;
    private double offset, target;
    private int button = NONE, pressedTab, pressY, pressOffset;
    private boolean dragging, thumb;

    public CreativeTabStrip(int count, int search, int inventory, double initialOffset) {
        // Preserve the real indices for native selection, skipping both fixed buttons.
        this(IntStream.range(0, count).filter(i -> i != search && i != inventory).toArray(), initialOffset);
    }

    public CreativeTabStrip(int[] visible, double initialOffset) {
        tabs = visible.clone();
        positions = new int[Arrays.stream(tabs).max().orElse(-1) + 1];
        Arrays.fill(positions, NONE);
        for (int i = 0; i < tabs.length; i++) positions[tabs[i]] = i;
        limit = Math.max(0, tabs.length * PITCH - HEIGHT);
        offset = target = Math.clamp(initialOffset, 0, limit);
    }

    public double offset() { return offset; }

    private int pixels() { return (int) Math.round(offset); }

    private int position(int index) {
        return index >= 0 && index < positions.length ? positions[index] : NONE;
    }

    public int y(int index) {
        return TOP + position(index) * PITCH - pixels();
    }

    public void reveal(int index) {
        int position = position(index);
        if (position < 0) return;
        int top = position * PITCH;
        target = offset = Math.clamp(pixels(), top + PITCH - HEIGHT, top);
    }

    public boolean contains(int x, int y) {
        return x >= -WIDTH && x < 0 && y >= TOP && y < BOTTOM;
    }

    public int hit(int x, int y) {
        if (dragging || x < -TAB_WIDTH || !contains(x, y)) return NONE;
        int position = (y - TOP + pixels()) / PITCH;
        return position < tabs.length ? tabs[position] : NONE;
    }

    public int scroll(int x, int y, int delta) {
        if (!contains(x, y)) return delta;
        // SDL reports 120 units per notch, including fractional notches on trackpads.
        if (button == NONE) target = Math.clamp(target - delta * (PITCH / 120.0), 0, limit);
        return 0;
    }

    public void advance(long elapsedMillis) {
        if (offset == target) return;
        offset += (target - offset) * (1 - Math.exp(-elapsedMillis / 32.0));
        if (Math.abs(target - offset) < 0.25) offset = target;
    }

    public int thumbHeight() {
        return Math.max(12, HEIGHT * HEIGHT / (HEIGHT + limit));
    }

    public int thumbY() {
        return TOP + (limit == 0 ? 0 : (int) Math.round(offset * (HEIGHT - thumbHeight()) / limit));
    }

    public boolean press(int x, int y, int button) {
        if (!contains(x, y)) return false;
        this.button = button;
        target = offset = pressOffset = pixels();
        pressY = y;
        thumb = x < -TAB_WIDTH;
        dragging = thumb;
        pressedTab = hit(x, y);
        if (thumb && button == 0 && (y < thumbY() || y >= thumbY() + thumbHeight())) {
            pressY = thumbY() + thumbHeight() / 2;
            drag(y, button);
        }
        return true;
    }

    public boolean drag(int y, int button) {
        if (button != this.button || button == NONE) return false;
        int dy = y - pressY;
        if (button == 0 && (dragging || Math.abs(dy) >= 3)) {
            dragging = true;
            double shift = thumb ? dy * (double) limit / Math.max(1, HEIGHT - thumbHeight()) : -dy;
            target = offset = Math.clamp(pressOffset + shift, 0, limit);
        }
        return true;
    }

    /** Let vanilla select only a click that started and ended on the same tab. */
    public boolean consumeRelease(int x, int y, int button) {
        if (!drag(y, button)) return contains(x, y);
        boolean click = button == 0 && !dragging && pressedTab != NONE && pressedTab == hit(x, y);
        this.button = NONE;
        dragging = false;
        return !click;
    }
}
