package net.minecraft.world.level.biome;

import java.util.List;

public record CheckerboardColumnBiomeSource<T>(List<T> biomes, int scale) implements NoiseBiomeResolver<T> {
    public CheckerboardColumnBiomeSource {
        biomes = List.copyOf(biomes);
        if (biomes.isEmpty() || scale < 0 || scale > 62) throw new IllegalArgumentException("Invalid checkerboard");
    }

    @Override public T getNoiseBiome(int x, int y, int z) {
        int shift = scale + 2;
        return biomes.get(Math.floorMod((x >> shift) + (z >> shift), biomes.size()));
    }
}
