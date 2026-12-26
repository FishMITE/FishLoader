package org.moddedmite.fishloader.builtin.worldgen.api;

/** A non-empty, half-open range of absolute block heights. */
public record HeightRange(int minY, int height) {
    public HeightRange {
        if (height <= 0 || (long) minY + height > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid height range " + minY + " + " + height);
        }
    }

    public int endY() { return minY + height; }

    public boolean contains(int y) { return y >= minY && y < endY(); }

    public int sectionIndex(int y) {
        if (!contains(y)) throw new IndexOutOfBoundsException("Y " + y + " outside " + this);
        return Math.floorDiv(y, 16) - Math.floorDiv(minY, 16);
    }

    public int sectionCount() { return sectionIndex(endY() - 1) + 1; }
}
