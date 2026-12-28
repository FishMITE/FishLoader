package org.moddedmite.fishloader.builtin.highway.api.worldgen;

import net.minecraft.world.level.LevelHeightAccessor;

/** A non-empty, half-open range of absolute block heights. */
public record HeightRange(int minY, int height) implements LevelHeightAccessor {
    @Override public int getMinY() { return minY; }
    @Override public int getHeight() { return height; }

    public HeightRange {
        if (height <= 0 || (long) minY + height > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid height range " + minY + " + " + height);
        }
    }

    public int endY() { return minY + height; }

    public boolean contains(int y) { return y >= minY && y < endY(); }

    public int sectionIndex(int y) {
        if (!contains(y)) throw new IndexOutOfBoundsException("Y " + y + " outside " + this);
        return getSectionIndex(y);
    }

    public int sectionCount() { return getSectionsCount(); }
}
