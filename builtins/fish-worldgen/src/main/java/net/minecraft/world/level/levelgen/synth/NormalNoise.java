package net.minecraft.world.level.levelgen.synth;

import net.minecraft.util.RandomSource;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Immutable noise definition. Creation consumes the supplied stream, sampling never does. */
public record NormalNoise(int baseOctave, int octaveCount, double baseAmplitude,
                          Normalization normalize, List<Double> modifiers) {
    public enum Normalization { ENABLED, DISABLED, LEGACY }

    private static final Codec<Normalization> MODE = Codec.either(Codec.BOOL, Codec.STRING.validate(s ->
            s.equals("legacy") ? DataResult.success(s) : DataResult.error(() -> "Expected legacy")))
            .xmap(e -> e.map(b -> b ? Normalization.ENABLED : Normalization.DISABLED, s -> Normalization.LEGACY),
                    n -> n == Normalization.LEGACY ? Either.right("legacy") : Either.left(n == Normalization.ENABLED));

    public static final Codec<NormalNoise> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(-32, 32).fieldOf("base_octave").forGetter(NormalNoise::baseOctave),
            Codec.intRange(1, 32).optionalFieldOf("octave_count", 1).forGetter(NormalNoise::octaveCount),
            Codec.doubleRange(1e-5f, 1e6).optionalFieldOf("base_amplitude", 1d).forGetter(NormalNoise::baseAmplitude),
            MODE.optionalFieldOf("normalize", Normalization.ENABLED).forGetter(NormalNoise::normalize),
            Codec.doubleRange(0, 1e6).listOf().optionalFieldOf("amplitude_modifiers", List.of()).forGetter(NormalNoise::modifiers)
    ).apply(i, NormalNoise::new));

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private int baseOctave, count = 1;
        private double amplitude = 1;
        private Normalization mode = Normalization.ENABLED;
        private final List<Double> modifiers = new ArrayList<>();

        public Builder setBaseOctave(int value) { baseOctave = value; return this; }
        public Builder setBaseAmplitude(double value) { amplitude = value; return this; }
        public Builder setNormalize(boolean value) {
            mode = value ? Normalization.ENABLED : Normalization.DISABLED;
            return this;
        }
        public Builder setLegacyNormalization() { mode = Normalization.LEGACY; return this; }
        public Builder setOctaveCount(int value) {
            if (!modifiers.isEmpty() || value < 1 || value > 32) throw new IllegalArgumentException("Invalid octave count");
            count = value;
            return this;
        }
        public Builder setAmplitudeModifier(int index, double value) {
            Objects.checkIndex(index, count);
            while (modifiers.size() < count) modifiers.add(1d);
            modifiers.set(index, value);
            return this;
        }
        public NormalNoise build() { return new NormalNoise(baseOctave, count, amplitude, mode, modifiers); }
    }

    public NormalNoise(int baseOctave, int octaveCount) {
        this(baseOctave, octaveCount, 1, Normalization.ENABLED, List.of());
    }

    public NormalNoise {
        Objects.requireNonNull(normalize);
        modifiers = List.copyOf(modifiers);
        if (baseOctave < -32 || baseOctave > 32) throw new IllegalArgumentException("$.base_octave outside [-32,32]");
        if (octaveCount < 1 || octaveCount > 32) throw new IllegalArgumentException("$.octave_count outside [1,32]");
        if (!(baseAmplitude >= 1e-5f && baseAmplitude <= 1e6)) throw new IllegalArgumentException("$.base_amplitude");
        if (!modifiers.isEmpty() && modifiers.size() != octaveCount
                || modifiers.stream().anyMatch(v -> !(v >= 0 && v <= 1e6))) {
            throw new IllegalArgumentException("Invalid $.amplitude_modifiers for octave_count " + octaveCount);
        }
    }

    private double modifier(int i) { return modifiers.isEmpty() ? 1 : modifiers.get(i); }

    private double initialWeight() {
        return Math.scalb(1d, octaveCount - 1) / (Math.scalb(1d, octaveCount) - 1);
    }

    private double[] amplitudes() {
        double[] weights = new double[octaveCount];
        double a = baseAmplitude * (normalize == Normalization.DISABLED ? 1 : initialWeight());
        for (int i = 0; i < weights.length; i++, a *= 0.5) weights[i] = a * modifier(i);
        return weights;
    }

    private double factor(double[] weights) {
        double variance = 0;
        int first = octaveCount, last = -1;
        for (int i = 0; i < weights.length; i++) {
            if (weights[i] == 0) continue;
            first = Math.min(first, i);
            last = i;
            double deviation = 0.2702247831245211 * weights[i];
            variance += deviation * deviation;
        }
        if (variance == 0) return 0;
        if (normalize == Normalization.LEGACY) {
            return baseAmplitude * 0.5 * (1d / 3) / (0.1 * (1 + 1d / (last - first + 1)));
        }
        return Arrays.stream(weights).sum() * (1d / 3) / (Math.sqrt(variance) * Math.sqrt(2));
    }

    public NoiseStack create(RandomSource random) {
        var first = random.forkPositional();
        var second = random.forkPositional();
        var layers = new ArrayList<Noise.Layer>();
        double[] weights = amplitudes();
        double scale = factor(weights);
        for (int i = 0; i < octaveCount; i++) {
            if (weights[i] == 0) continue;
            double frequency = Math.scalb(1d, baseOctave + i);
            String name = "octave_" + (baseOctave + i);
            float amplitude = (float) (scale * weights[i]);
            layers.add(new Noise.Layer(new PerlinNoise(first.fromHashOf(name)), frequency, amplitude));
            layers.add(new Noise.Layer(new PerlinNoise(second.fromHashOf(name)), frequency * 1.0181268882175227, amplitude));
        }
        return new NoiseStack(layers);
    }

    public NoiseStack legacyNether(RandomSource random) {
        if (baseOctave + octaveCount > 1) throw new IllegalArgumentException("Positive legacy Nether octave");
        var layers = new ArrayList<Noise.Layer>();
        float scale = (float) (factor(amplitudes()) * baseAmplitude);
        for (double multiplier : new double[]{1, 1.0181268882175227}) {
            Noise[] levels = new Noise[octaveCount];
            for (int i = -baseOctave; i >= 0; i--) {
                boolean used = i < octaveCount && modifier(i) != 0;
                if (i == -baseOctave || used) {
                    Noise level = new PerlinNoise(random);
                    if (used) levels[i] = level;
                } else random.consumeCount(262);
            }
            for (int i = 0; i < octaveCount; i++) {
                if (levels[i] == null) continue;
                float amplitude = (float) (Math.scalb(initialWeight(), -i) * modifier(i));
                layers.add(new Noise.Layer(levels[i], Math.scalb(multiplier, baseOctave + i), amplitude * scale));
            }
        }
        return new NoiseStack(layers);
    }
}
