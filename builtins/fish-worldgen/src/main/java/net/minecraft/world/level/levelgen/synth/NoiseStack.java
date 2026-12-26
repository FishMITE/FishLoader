package net.minecraft.world.level.levelgen.synth;

import java.util.List;
import net.minecraft.world.level.levelgen.synth.Noise.Layer;

public record NoiseStack(List<Layer> layers) implements Noise {
    public NoiseStack { layers = List.copyOf(layers); }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final List<Layer> layers = new java.util.ArrayList<>();
        public Builder add(Noise noise, double frequency, float amplitude) {
            layers.add(new Layer(noise, frequency, amplitude));
            return this;
        }
        public Builder addStack(NoiseStack stack, double frequency, float amplitude) {
            for (var layer : stack.layers) add(layer.noise(), layer.frequency() * frequency, layer.amplitude() * amplitude);
            return this;
        }
        public NoiseStack build() { return new NoiseStack(layers); }
    }

    @Override public float get(double x, double y, double z) {
        float sum = 0;
        for (Layer layer : layers) {
            double f = layer.frequency();
            sum += layer.amplitude() * layer.noise().get(x * f, y * f, z * f);
        }
        return sum;
    }

    @Override public float get(double x, double z) {
        float sum = 0;
        for (Layer layer : layers) {
            sum += layer.amplitude() * layer.noise().get(x * layer.frequency(), z * layer.frequency());
        }
        return sum;
    }
}
