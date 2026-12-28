package net.minecraft.world.level.levelgen.heightproviders;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import java.util.List;

@FunctionalInterface
public interface HeightProvider {
    int sample(RandomSource random, HeightRange range);

    static HeightProvider constant(VerticalAnchor anchor) { return (r,h) -> anchor.resolveY(h); }

    static HeightProvider uniform(VerticalAnchor from, VerticalAnchor to) {
        return (r,h) -> {
            int a = from.resolveY(h), b = to.resolveY(h);
            return b < a ? a : r.nextIntBetweenInclusive(a,b);
        };
    }

    static HeightProvider trapezoid(VerticalAnchor from, VerticalAnchor to, int plateau) {
        if (plateau < 0) throw new IllegalArgumentException("Negative plateau");
        return (r,h) -> {
            int a = from.resolveY(h), width = to.resolveY(h)-a;
            if (width < 0) return a;
            if (width <= plateau) return a + r.nextInt(width+1);
            int slope = (width-plateau)/2;
            return a + r.nextInt(width-slope+1) + r.nextInt(slope+1);
        };
    }

    static HeightProvider biasedToBottom(VerticalAnchor from, VerticalAnchor to, int inner, boolean very) {
        if (inner < 1) throw new IllegalArgumentException("Invalid inner");
        return (r,h) -> {
            int a = from.resolveY(h), b = to.resolveY(h);
            if (b-a < inner) return a;
            if (!very) return a + r.nextInt(r.nextInt(b-a-inner+1)+inner);
            int upper = between(r,a+inner,b);
            return between(r,a,between(r,a,upper-1)-1+inner);
        };
    }

    private static int between(RandomSource r, int a, int b) {
        return b <= a ? a : r.nextIntBetweenInclusive(a,b);
    }

    record Weighted(int weight, HeightProvider value) {
        public Weighted { if (weight <= 0) throw new IllegalArgumentException("Invalid weight"); }
    }

    static HeightProvider weightedList(List<Weighted> entries) {
        var list = List.copyOf(entries);
        int total = list.stream().mapToInt(Weighted::weight).reduce(Math::addExact).orElseThrow();
        return (r,h) -> {
            int pick = r.nextInt(total);
            for (var entry : list) if ((pick -= entry.weight) < 0) return entry.value.sample(r,h);
            throw new AssertionError();
        };
    }
}
