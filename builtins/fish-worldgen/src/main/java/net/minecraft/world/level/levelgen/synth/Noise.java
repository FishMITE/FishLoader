package net.minecraft.world.level.levelgen.synth;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

@FunctionalInterface
public interface Noise {
    float get(double x, double y, double z);

    default float get(double x, double z) { return get(x, 0, z); }

    default DensitySampler scaled(double xzScale, double yScale) {
        return (x, y, z) -> get(x * xzScale, y * yScale, z * xzScale);
    }

    record Layer(Noise noise, double frequency, float amplitude) {
        public Layer { Objects.requireNonNull(noise); }
    }
}
