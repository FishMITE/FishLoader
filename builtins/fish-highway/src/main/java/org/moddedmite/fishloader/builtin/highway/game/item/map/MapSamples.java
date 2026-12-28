package org.moddedmite.fishloader.builtin.highway.game.item.map;

/** Per-pixel (slot, count) pairs, prefixed by their number. R196 breaks ties by lowest slot. */
public final class MapSamples {
    private MapSamples() {}

    public static void add(int[] samples, int slot, int weight) {
        int end = 1 + 2 * samples[0];
        for (int i = 1; i < end; i += 2) {
            if (samples[i] == slot) {
                samples[i + 1] += weight;
                return;
            }
        }
        samples[end] = slot;
        samples[end + 1] = weight;
        samples[0]++;
    }

    public static int winner(int[] samples) {
        int best = 0, count = 0;
        for (int i = 1; i <= 2 * samples[0]; i += 2) {
            int weight = samples[i + 1];
            if (weight > count || (weight == count && samples[i] < best)) {
                count = weight;
                best = samples[i];
            }
        }
        return best;
    }
}
