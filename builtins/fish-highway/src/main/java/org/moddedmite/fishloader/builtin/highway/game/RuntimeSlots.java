package org.moddedmite.fishloader.builtin.highway.game;

/** R196 in-memory limits. The item constructor takes a biased index, including for ItemBlock. */
public final class RuntimeSlots {
    public static final int BLOCK_COUNT = 1 << 12;
    public static final int ITEM_COUNT = 32000;
    public static final int ITEM_OFFSET = 256;

    private RuntimeSlots() {}
}
