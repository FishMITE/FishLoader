package org.moddedmite.fishloader.builtin.raytracing.scene;

import java.util.Arrays;

/** Reusable scratch page, copied by the sink before the next read. */
public final class VoxelPage {
    final int[] words;
    int[] torches = new int[8];
    int count;
    int[] emitters = new int[8];
    int emitterCount;
    private final int[] lavaSamples = new int[64];

    public void emit(int x, int y, int z, int mount, int level, int kind) {
        if (level <= 0) return;
        if (kind == LightGrid.LAVA) {
            // A connected pool must not evict every small lamp. Keep one sample per 4³ cell.
            int cell = (x >> 2) | (z >> 2) << 2 | (y >> 2) << 4;
            int index = lavaSamples[cell] - 1;
            if (index >= 0) {
                int old = emitters[index];
                int ox = old & 15, oy = old >> 8 & 15, oz = old >> 4 & 15;
                if (y > oy || (y == oy && centerDistance(x, z) < centerDistance(ox, oz)))
                    emitters[index] = (old & ~4095) | x | z << 4 | y << 8;
                return;
            }
            lavaSamples[cell] = emitterCount + 1;
        }
        if (emitterCount == emitters.length) emitters = Arrays.copyOf(emitters, emitterCount * 2);
        emitters[emitterCount++] = x | z << 4 | y << 8 | (mount & 7) << 12
                | Math.min(level, 15) << 15 | kind << 19;
    }

    private static int centerDistance(int x, int z) {
        return Math.abs(2 * (x & 3) - 3) + Math.abs(2 * (z & 3) - 3);
    }

    VoxelPage() { this(false); }

    VoxelPage(boolean detailed) {
        words = new int[detailed ? 128 + 1024 : 128];
    }

    public void torch(int x, int y, int z, int mount, int level) {
        if (level <= 0) return;
        if (count == torches.length) torches = Arrays.copyOf(torches, count * 2);
        torches[count++] = x | z << 4 | y << 8 | (mount & 7) << 12 | level << 16;
    }

    public void shape(int x, int y, int z, int code) {
        occupy(x, y, z);
        material(x, y, z, code);
    }

    public void water(int x, int y, int z) {
        material(x, y, z, VoxelShape.WATER);
    }

    private void material(int x, int y, int z, int code) {
        int bit = x | z << 4 | y << 8;
        words[128 + (bit >>> 2)] |= code << ((bit & 3) * 8);
    }

    void clear() {
        count = emitterCount = 0;
        Arrays.fill(lavaSamples, 0);
        Arrays.fill(words, 0);
    }

    public void occupy(int x, int y, int z) {
        int bit = x | z << 4 | y << 8;
        words[bit >>> 5] |= 1 << (bit & 31);
    }
}
