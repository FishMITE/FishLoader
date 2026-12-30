package net.minecraft.world.level.levelgen.feature.stateproviders;

import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;

@FunctionalInterface
public interface TerrainStateSampler<S> {
    S getState(RandomSource random, Pos pos);

    default S getOptionalState(RegionView<S> region, RandomSource random, Pos pos) {
        return getState(random, pos);
    }

    default S getState(RegionView<S> region, RandomSource random, Pos pos) {
        S result = getOptionalState(region, random, pos);
        return result == null ? region.get(pos.x(), pos.y(), pos.z()) : result;
    }

    static <S> TerrainStateSampler<S> simple(S state) { return (r, p) -> state; }

    static <S> TerrainStateSampler<S> noiseThreshold(DensitySampler noise, float threshold, S low, S high) {
        return (r, p) -> noise.sampleValue(p.x(), p.y(), p.z()) < threshold ? low : high;
    }

    static <S> TerrainStateSampler<S> noiseProvider(Noise noise, float scale, List<S> states) {
        var list = List.copyOf(states);
        if (list.isEmpty()) throw new IllegalArgumentException("Empty noise_provider states");
        return (r, p) -> {
            double v = noise.get(p.x() * scale, p.y() * scale, p.z() * scale);
            double clamped = Math.max(0.0, Math.min(0.9999, (1.0 + v) / 2.0));
            return list.get((int) (clamped * list.size()));
        };
    }

    static <S> TerrainStateSampler<S> noiseThresholdProvider(Noise noise, float scale, float threshold,
                                                            float highChance, S defaultState,
                                                            List<S> lowStates, List<S> highStates) {
        var lows = List.copyOf(lowStates);
        var highs = List.copyOf(highStates);
        if (highChance < 0 || highChance > 1) throw new IllegalArgumentException("Invalid high_chance");
        return (r, p) -> {
            double v = noise.get(p.x() * scale, p.y() * scale, p.z() * scale);
            if (v < threshold) {
                return lows.isEmpty() ? defaultState : lows.get(r.nextInt(lows.size()));
            }
            return r.nextFloat() < highChance && !highs.isEmpty()
                    ? highs.get(r.nextInt(highs.size())) : defaultState;
        };
    }

    record Entry<S>(S state, int weight) {
        public Entry { if (weight <= 0) throw new IllegalArgumentException("Invalid weight"); }
    }

    static <S> TerrainStateSampler<S> weighted(List<Entry<S>> entries) {
        var list = List.copyOf(entries);
        int total = list.stream().mapToInt(Entry::weight).reduce(Math::addExact).orElseThrow();
        return (r, p) -> {
            int pick = r.nextInt(total);
            for (var e : list) if ((pick -= e.weight) < 0) return e.state;
            throw new AssertionError();
        };
    }
}
