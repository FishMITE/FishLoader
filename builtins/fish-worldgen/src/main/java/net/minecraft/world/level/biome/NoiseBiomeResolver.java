package net.minecraft.world.level.biome;

@FunctionalInterface
public interface NoiseBiomeResolver<T> {
    T getNoiseBiome(int quartX, int quartY, int quartZ);
}
