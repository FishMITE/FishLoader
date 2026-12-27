package net.minecraft.world.level.levelgen.synth;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

public record BlendedNoise(double xzScale, double yScale, double xzFactor, double yFactor, double smearScaleMultiplier) {
    public BlendedNoise {
        for (double v : new double[]{xzScale, yScale, xzFactor, yFactor}) {
            if (!(v >= 0.001 && v <= 1000)) throw new IllegalArgumentException("Invalid blended noise scale " + v);
        }
        if (!(smearScaleMultiplier >= 1 && smearScaleMultiplier <= 8)) throw new IllegalArgumentException("Invalid smear");
    }

    private static Noise stack(RandomSource stream, int count, double smear, double scale) {
        var layers = new ArrayList<Noise.Layer>();
        double weight = scale / ((1 << count) - 1);
        for (int i = 0; i < count; i++) {
            double frequency = Math.scalb(1d, -i);
            layers.add(new Noise.Layer(new PerlinNoise(stream, smear * frequency), frequency, (float) (weight / frequency)));
        }
        return new NoiseStack(layers);
    }

    public DensitySampler compileSampler(RandomSource stream) {
        double h = 684.412 * xzScale, v = 684.412 * yScale, smear = v * smearScaleMultiplier;
        var low = stack(stream, 16, smear, 0.99998474f).scaled(h, v);
        var high = stack(stream, 16, smear, 0.99998474f).scaled(h, v);
        var selector = stack(stream, 8, smear / yFactor, 12.75).scaled(h / xzFactor, v / yFactor);
        return (x, y, z) -> {
            float t = selector.sampleValue(x, y, z) + 0.5f;
            if (t >= 1) return high.sampleValue(x, y, z);
            float a = low.sampleValue(x, y, z);
            return t <= 0 ? a : a + t * (high.sampleValue(x, y, z) - a);
        };
    }
}
