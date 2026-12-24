package org.moddedmite.fishloader.builtin.raytracing.scene;

import java.util.Arrays;

/**
 * World-aligned eight-block cells. The immutable snapshot follows the same ring as
 * voxel pages. Each cell carries its own local candidates, independent of eye order.
 */
public final class LightGrid {
    public static final int CAPACITY = 12;
    public static final int WORDS = 4096 * CAPACITY;
    public static final int TORCH = 1, REDSTONE = 2, LAVA = 3, FIRE = 4, GLOW = 5,
            LANTERN = 6, FURNACE = 7, LAMP = 8, GENERIC = 9;

    private final int[][] sources = new int[512][];
    private final float[] rank = new float[WORDS];
    private int[] snapshot = new int[WORDS];
    private SectionKey origin;
    private boolean dirty;

    void publish(int slot, VoxelPage page) {
        int count = page == null ? 0 : page.emitterCount;
        int[] old = sources[slot];
        if (count == 0 && old == null) return;
        if (count > 0 && old != null && old.length == count
                && Arrays.equals(old, 0, count, page.emitters, 0, count)) return;
        sources[slot] = count == 0 ? null : Arrays.copyOf(page.emitters, count);
        dirty = true;
    }

    static int cell(int x, int y, int z) {
        return (x & 15) | (z & 15) << 4 | (y & 15) << 8;
    }

    int[] build(SectionKey[] keys, SectionKey center) {
        if (!dirty && center.equals(origin)) return snapshot;
        dirty = false;
        origin = center;
        int[] next = new int[WORDS];
        Arrays.fill(rank, 0);
        for (int slot = 0; slot < sources.length; slot++) {
            if (sources[slot] == null) continue;
            var key = keys[slot];
            for (int source : sources[slot]) {
                int x = key.x() * 16 + (source & 15);
                int y = key.y() * 16 + (source >> 8 & 15);
                int z = key.z() * 16 + (source >> 4 & 15);
                insert(next, x, y, z, source >>> 12);
            }
        }
        if (!Arrays.equals(snapshot, next)) snapshot = next;
        return snapshot;
    }

    private void insert(int[] out, int x, int y, int z, int properties) {
        int level = properties >> 3 & 15;
        int radius = Math.min(level, 12);
        int minX = origin.x() * 2 - 8, minY = origin.y() * 2 - 8, minZ = origin.z() * 2 - 8;
        for (int cy = Math.max(minY, (y - radius) >> 3); cy <= Math.min(minY + 15, (y + radius) >> 3); cy++)
            for (int cz = Math.max(minZ, (z - radius) >> 3); cz <= Math.min(minZ + 15, (z + radius) >> 3); cz++)
                for (int cx = Math.max(minX, (x - radius) >> 3); cx <= Math.min(minX + 15, (x + radius) >> 3); cx++) {
                    int dx = x - cx * 8, dy = y - cy * 8, dz = z - cz * 8;
                    float px = Math.abs(dx - 3.5f), py = Math.abs(dy - 3.5f), pz = Math.abs(dz - 3.5f);
                    float a = Math.max(0, px - 4.5f), b = Math.max(0, py - 4.5f), c = Math.max(0, pz - 4.5f);
                    if (a*a + b*b + c*c >= radius*radius) continue;
                    // Minimum distance to the cell first, center distance breaks near ties.
                    float score = level * level / (1 + a*a + b*b + c*c + .05f * (px*px + py*py + pz*pz));
                    int base = cell(cx, cy, cz) * CAPACITY;
                    int i = base + CAPACITY - 1;
                    if (score <= rank[i]) continue;
                    while (i > base && score > rank[i - 1]) {
                        rank[i] = rank[i - 1];
                        out[i] = out[i - 1];
                        i--;
                    }
                    rank[i] = score;
                    // Signed coordinate offsets biased by 16, then mount, level and material.
                    out[i] = (dx + 16) | (dy + 16) << 6 | (dz + 16) << 12 | properties << 18;
                }
    }
}
