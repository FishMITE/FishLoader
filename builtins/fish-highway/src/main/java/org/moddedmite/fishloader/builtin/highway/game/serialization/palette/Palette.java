package org.moddedmite.fishloader.builtin.highway.game.serialization.palette;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.IntFunction;

import static org.moddedmite.fishloader.builtin.highway.game.serialization.palette.SimpleBitStorage.SIZE;

/** First occurrence determines the local index. Multiple legacy slots can name one block. */
public record Palette(List<String> names, SimpleBitStorage indices) {
    public static Palette pack(byte[] low, byte[] high, IntFunction<String> lookup) {
        if (low.length != SIZE || high != null && high.length != SIZE / 2) {
            throw new IllegalArgumentException("Invalid runtime block array length");
        }
        return pack(i -> slot(low, high, i), lookup);
    }

    public static Palette pack(int[] blocks, IntFunction<String> lookup) {
        if (blocks.length != SIZE) throw new IllegalArgumentException("Invalid section size");
        return pack(i -> blocks[i], lookup);
    }

    private static Palette pack(java.util.function.IntUnaryOperator read, IntFunction<String> lookup) {
        var names = new ArrayList<String>();
        var byName = new HashMap<String, Integer>();
        // Zero denotes an unseen slot. Resolve each runtime slot at most once.
        short[] bySlot = new short[SIZE];
        HashMap<Integer, Integer> overflow = null;
        for (int i = 0; i < SIZE; i++) {
            int slot = read.applyAsInt(i);
            if (slot < 0) throw new IllegalArgumentException("Invalid block slot " + slot);
            if (slot >= SIZE) {
                if (overflow == null) overflow = new HashMap<>();
                if (overflow.containsKey(slot)) continue;
            }
            if (slot >= SIZE || bySlot[slot] == 0) {
                int local = byName.computeIfAbsent(lookup.apply(slot), name -> {
                    names.add(name);
                    return names.size();
                });
                if (slot < SIZE) bySlot[slot] = (short) local;
                else overflow.put(slot, local);
            }
        }
        var indices = new SimpleBitStorage(names.size(), null);
        if (names.size() > 1) {
            for (int i = 0; i < SIZE; i++) {
                int slot = read.applyAsInt(i);
                indices.set(i, (slot < SIZE ? bySlot[slot] : overflow.get(slot)) - 1);
            }
        }
        return new Palette(List.copyOf(names), indices);
    }

    private static int slot(byte[] low, byte[] high, int i) {
        int upper = high == null ? 0 : (high[i >> 1] >>> ((i & 1) * 4)) & 15;
        return (low[i] & 255) | upper << 8;
    }

    /** Fresh runtime arrays, with the optional high nibble allocated only when needed. */
    public record Blocks(byte[] low, byte[] high) {}

    public static int[] unpackWide(int[] slots, int[] words) {
        if (words == null) throw new IllegalArgumentException("Missing packed indices");
        var indices = new SimpleBitStorage(slots.length, words);
        for (int slot : slots) if (slot < 0) throw new IllegalArgumentException("Invalid block slot " + slot);
        int[] blocks = new int[SIZE];
        for (int i = 0; i < SIZE; i++) blocks[i] = slots[indices.get(i)];
        return blocks;
    }

    public static Blocks unpack(int[] slots, int[] words) {
        if (words == null) throw new IllegalArgumentException("Missing packed indices");
        var indices = new SimpleBitStorage(slots.length, words);
        byte[] low = new byte[SIZE];
        byte[] high = null;
        for (int i = 0; i < SIZE; i++) {
            int slot = slots[indices.get(i)];
            if (slot < 0 || slot >= SIZE) throw new IllegalArgumentException("Invalid block slot " + slot);
            low[i] = (byte) slot;
            if (slot > 255) {
                if (high == null) high = new byte[SIZE / 2];
                high[i >> 1] |= (byte) ((slot >>> 8) << ((i & 1) * 4));
            }
        }
        return new Blocks(low, high);
    }
}
