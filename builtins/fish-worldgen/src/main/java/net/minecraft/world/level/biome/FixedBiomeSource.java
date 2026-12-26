package net.minecraft.world.level.biome;

import java.util.Objects;

public record FixedBiomeSource<T>(T biome) implements NoiseBiomeResolver<T> {
    public FixedBiomeSource { Objects.requireNonNull(biome); }
    @Override public T getNoiseBiome(int x, int y, int z) { return biome; }
}
