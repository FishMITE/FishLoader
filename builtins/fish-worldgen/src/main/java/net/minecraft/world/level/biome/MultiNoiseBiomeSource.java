package net.minecraft.world.level.biome;

import java.util.Objects;

public record MultiNoiseBiomeSource<T>(Climate.ParameterList<T> parameters, Climate.Sampler sampler)
        implements NoiseBiomeResolver<T> {
    public MultiNoiseBiomeSource {
        Objects.requireNonNull(parameters);
        Objects.requireNonNull(sampler);
    }

    @Override public T getNoiseBiome(int x, int y, int z) {
        return parameters.findValue(sampler.sample(x,y,z));
    }
}
