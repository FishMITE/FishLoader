package net.minecraft.world.level;

/** Absolute block and section bounds are inclusive. Index conversion does not check bounds. */
public interface LevelHeightAccessor {
    int getMinY();
    int getHeight();

    default int getMaxY() { return getMinY() + (getHeight() - 1); }
    default int getMinSectionY() { return Math.floorDiv(getMinY(), 16); }
    default int getMaxSectionY() { return Math.floorDiv(getMaxY(), 16); }
    default int getSectionsCount() { return getMaxSectionY() - getMinSectionY() + 1; }
    default int getSectionIndex(int blockY) { return getSectionIndexFromSectionY(Math.floorDiv(blockY, 16)); }
    default int getSectionIndexFromSectionY(int sectionY) { return sectionY - getMinSectionY(); }
    default int getSectionYFromSectionIndex(int index) { return index + getMinSectionY(); }
    default boolean isInsideBuildHeight(int blockY) { return blockY >= getMinY() && blockY <= getMaxY(); }
    default boolean isOutsideBuildHeight(int blockY) { return !isInsideBuildHeight(blockY); }
}
