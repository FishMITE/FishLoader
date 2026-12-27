package net.minecraft.world.level.biome;

import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

public record TheEndBiomeSource<T>(T end, T highlands, T midlands, T islands, T barrens, DensitySampler erosion)
        implements NoiseBiomeResolver<T> {
    @Override public T getNoiseBiome(int x, int y, int z) {
        int cx = x >> 2, cz = z >> 2;
        if ((long) cx*cx + (long) cz*cz <= 4096) return end;
        float h = erosion.sampleValue(cx*16+8, y*4, cz*16+8);
        if (h > 0.25f) return highlands;
        if (h >= -0.0625f) return midlands;
        return h < -0.21875f ? islands : barrens;
    }
}
