package net.minecraft.world.level.levelgen.feature.stateproviders;

import java.util.List;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

@FunctionalInterface
public interface BlockStateProvider<S> {
    S getState(RandomSource random, Pos pos);

    default S getOptionalState(RegionView<S> region, RandomSource random, Pos pos) {
        return getState(random,pos);
    }

    default S getState(RegionView<S> region, RandomSource random, Pos pos) {
        S result = getOptionalState(region,random,pos);
        return result == null ? region.get(pos.x(),pos.y(),pos.z()) : result;
    }

    static <S> BlockStateProvider<S> simple(S state) { return (r,p) -> state; }

    static <S> BlockStateProvider<S> noiseThreshold(DensitySampler noise, float threshold, S low, S high) {
        return (r,p) -> noise.sampleValue(p.x(),p.y(),p.z()) < threshold ? low : high;
    }

    record Entry<S>(S state, int weight) {
        public Entry { if (weight <= 0) throw new IllegalArgumentException("Invalid weight"); }
    }

    static <S> BlockStateProvider<S> weighted(List<Entry<S>> entries) {
        var list = List.copyOf(entries);
        int total = list.stream().mapToInt(Entry::weight).reduce(Math::addExact).orElseThrow();
        return (r,p) -> {
            int pick = r.nextInt(total);
            for (var e : list) if ((pick -= e.weight) < 0) return e.state;
            throw new AssertionError();
        };
    }
}
