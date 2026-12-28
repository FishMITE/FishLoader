package org.moddedmite.fishloader.builtin.highway.game.registry;

/** R196 in-memory limits. The item constructor takes a biased index, including for ItemBlock. */
public final class RuntimeSlots {
    public static final int BLOCK_COUNT = 1 << 12;
    // Falling blocks also carry eight metadata bits in a positive spawn argument.
    public static final int BLOCK_BITS = 23;
    public static final int BLOCK_LIMIT = 1 << BLOCK_BITS;
    public static final int BLOCK_MASK = BLOCK_LIMIT - 1;
    public static final int ITEM_COUNT = 32000;
    public static final int ITEM_OFFSET = 256;

    public static final int ITEM_LIMIT = Integer.MAX_VALUE - 8;

    static int grow(int current, int required, int limit) {
        if (required < 0 || required > limit) throw new IllegalArgumentException("Invalid capacity " + required);
        if (required <= current) return current;
        return (int) Math.min(limit, Math.max(required, current + (long) current / 2));
    }

    private RuntimeSlots() {}
}
