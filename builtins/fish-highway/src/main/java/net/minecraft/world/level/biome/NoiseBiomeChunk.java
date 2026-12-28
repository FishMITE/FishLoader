package net.minecraft.world.level.biome;

import net.minecraft.world.level.LevelHeightAccessor;

/** Vertical limits apply before cache lookup, including the zoom kernel's outer samples. */
public record NoiseBiomeChunk<B>(LevelHeightAccessor heights, NoiseBiomeResolver<B> source) implements NoiseBiomeResolver<B> {
    @Override public B getNoiseBiome(int x, int y, int z) {
        int min = heights.getMinSectionY() * 4;
        int max = heights.getMaxSectionY() * 4 + 3;
        return source.getNoiseBiome(x,Math.clamp(y,min,max),z);
    }
}
