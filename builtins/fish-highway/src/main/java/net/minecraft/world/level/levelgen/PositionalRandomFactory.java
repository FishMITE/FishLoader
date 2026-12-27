package net.minecraft.world.level.levelgen;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

public interface PositionalRandomFactory {
    RandomSource at(int x, int y, int z);
    RandomSource fromSeed(long seed);
    RandomSource fromHashOf(String name);
    default RandomSource fromHashOf(Identifier id) { return fromHashOf(id.toString()); }

    static long positionSeed(int x, int y, int z) {
        // The first multiply intentionally overflows as an int.
        long v = x * 3129871 ^ z * 116129781L ^ y;
        return (v * v * 42317861L + v * 11) >> 16;
    }
}
