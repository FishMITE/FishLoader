package org.moddedmite.fishloader.builtin.highway.game.serialization.palette;

import java.util.Arrays;
import java.util.Objects;

import static org.moddedmite.fishloader.builtin.highway.game.serialization.palette.SimpleBitStorage.SIZE;

/** One optional section channel. Keep reads indexed and bound the linear search on writes. */
public final class SectionIntStorage {
    private static final int MAX_PALETTE = 256;
    private int[] values;
    private short[] counts;
    private SimpleBitStorage indices;
    private int used;

    public SectionIntStorage(int initial) {
        values = new int[]{initial};
        counts = new short[]{SIZE};
        used = 1;
    }

    public static SectionIntStorage copyOf(int[] data) {
        if (data.length != SIZE) throw new IllegalArgumentException("Invalid section length");
        var storage = new SectionIntStorage(data[0]);
        for (int i = 1; i < SIZE; i++) storage.set(i, data[i]);
        return storage;
    }

    public int get(int index) {
        if (counts == null) return values[index];
        if (indices != null) return values[indices.get(index)];
        Objects.checkIndex(index, SIZE);
        return values[0];
    }

    public void set(int index, int value) {
        Objects.checkIndex(index, SIZE);
        if (counts == null) {
            values[index] = value;
            return;
        }
        int old = indices == null ? 0 : indices.get(index);
        if (values[old] == value) return;
        int free = -1;
        for (int i = 0; i < used; i++) {
            if (counts[i] == 0) {
                free = i;
            } else if (values[i] == value) {
                counts[old]--;
                if (++counts[i] == SIZE) {
                    values = new int[]{value};
                    counts = new short[]{SIZE};
                    indices = null;
                    used = 1;
                } else {
                    indices.set(index, i);
                }
                return;
            }
        }
        // Replacing the last occurrence can reuse its index without touching any packed word.
        if (counts[old] == 1) {
            values[old] = value;
            return;
        }
        if (free < 0) {
            if (used == MAX_PALETTE) {
                values = snapshot();
                counts = null;
                indices = null;
                values[index] = value;
                return;
            }
            if (used == values.length) grow();
            free = used++;
        }
        counts[old]--;
        counts[free] = 1;
        values[free] = value;
        indices.set(index, free);
    }

    private void grow() {
        int capacity = values.length * 2;
        var next = new SimpleBitStorage(capacity, null);
        if (indices != null) {
            for (int i = 0; i < SIZE; i++) next.set(i, indices.get(i));
        }
        values = Arrays.copyOf(values, capacity);
        counts = Arrays.copyOf(counts, capacity);
        indices = next;
    }

    public int[] snapshot() {
        if (counts == null) return values.clone();
        int[] result = new int[SIZE];
        if (indices == null) Arrays.fill(result, values[0]);
        else for (int i = 0; i < SIZE; i++) result[i] = values[indices.get(i)];
        return result;
    }

    public String layout() {
        if (counts == null) return "direct";
        return indices == null ? "single" : "palette/" + values.length;
    }

    public boolean uniformZero() {
        return counts != null && indices == null && values[0] == 0;
    }

    /** Array payload only, excluding headers and references. */
    public int payloadBytes() {
        return values.length * Integer.BYTES + (counts == null ? 0 : counts.length * Short.BYTES)
                + (indices == null ? 0 : indices.getRaw().length * Integer.BYTES);
    }
}
