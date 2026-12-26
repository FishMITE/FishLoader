package net.minecraft.world.level.levelgen;

import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.biome.Climate;
import java.util.Objects;

public record NoiseRouter(DensitySampler temperature, DensitySampler vegetation, DensitySampler continents,
                          DensitySampler erosion, DensitySampler depth, DensitySampler ridges,
                          DensitySampler chunkSurfaceLevel, DensitySampler finalDensity) {
    public NoiseRouter {
        Objects.requireNonNull(temperature);
        Objects.requireNonNull(vegetation);
        Objects.requireNonNull(continents);
        Objects.requireNonNull(erosion);
        Objects.requireNonNull(depth);
        Objects.requireNonNull(ridges);
        Objects.requireNonNull(chunkSurfaceLevel);
        Objects.requireNonNull(finalDensity);
    }

    public Climate.Sampler createClimateSampler() {
        return new Climate.Sampler(temperature, vegetation, continents, erosion, depth, ridges);
    }
}
