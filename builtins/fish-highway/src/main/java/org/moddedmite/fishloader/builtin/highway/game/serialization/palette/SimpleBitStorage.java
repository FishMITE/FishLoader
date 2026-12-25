package org.moddedmite.fishloader.builtin.highway.game.serialization.palette;

import java.util.Objects;

/** Fixed-size section indices. Values never straddle 32-bit NBT words. */
public final class SimpleBitStorage {
    public static final int SIZE = 4096;
    private final int bits;
    private final int perWord;
    private final int mask;
    private final int paletteSize;
    private final int[] data;

    public SimpleBitStorage(int paletteSize, int[] words) {
        if (paletteSize < 1 || paletteSize > SIZE) throw new IllegalArgumentException("Invalid palette size");
        this.paletteSize = paletteSize;
        bits = Integer.SIZE - Integer.numberOfLeadingZeros(paletteSize - 1);
        perWord = bits == 0 ? SIZE : Integer.SIZE / bits;
        mask = (1 << bits) - 1;
        int length = bits == 0 ? 0 : (SIZE + perWord - 1) / perWord;
        data = words == null ? new int[length] : words;
        if (data.length != length) throw new IllegalArgumentException("Expected " + length + " packed words");
        for (int i = 0; words != null && i < length; i++) {
            int used = Math.min(perWord, SIZE - i * perWord) * bits;
            if (used < 32 && (data[i] >>> used) != 0) throw new IllegalArgumentException("Nonzero padding");
        }
    }

    public int get(int index) {
        Objects.checkIndex(index, SIZE);
        if (bits == 0) return 0;
        int value = (data[index / perWord] >>> (index % perWord * bits)) & mask;
        if (value >= paletteSize) throw new IllegalArgumentException("Invalid palette index " + value + " at " + index);
        return value;
    }

    public void set(int index, int value) {
        Objects.checkIndex(index, SIZE);
        if (value < 0 || value >= paletteSize) throw new IllegalArgumentException("Invalid palette index " + value);
        if (bits == 0) return;
        int word = index / perWord;
        int shift = index % perWord * bits;
        data[word] = (data[word] & ~(mask << shift)) | (value << shift);
    }

    public int[] getRaw() {
        return data;
    }
}
