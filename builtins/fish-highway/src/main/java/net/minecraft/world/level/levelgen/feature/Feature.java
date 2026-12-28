package net.minecraft.world.level.levelgen.feature;

import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

@FunctionalInterface
public interface Feature<S> {
    record Pos(int x, int y, int z) {
        public Pos offset(int dx, int dy, int dz) { return new Pos(x+dx,y+dy,z+dz); }
        public boolean writable(GenerationRegion<?> region) {
            return region.heights().contains(y) && region.canWriteChunk(x >> 4,z >> 4);
        }
    }

    boolean place(GenerationRegion<S> region, RandomSource random, Pos origin);

    static <S> Feature<S> simpleBlock(BlockStateProvider<S> state) {
        return replace((region,p) -> true,state);
    }

    static <S> Feature<S> replace(BlockPredicate<S> test, BlockStateProvider<S> state) {
        return (region,r,p) -> {
            if (!p.writable(region) || !test.test(region,p)) return false;
            region.set(p.x,p.y,p.z,state.getState(region,r,p));
            return true;
        };
    }

    static <S> Feature<S> randomSelector(List<Feature<S>> features) {
        var options = List.copyOf(features);
        if (options.isEmpty()) throw new IllegalArgumentException("Empty selector");
        return (region,r,p) -> options.get(r.nextInt(options.size())).place(region,r,p);
    }

    static <S> Feature<S> sequence(List<Feature<S>> features) {
        var ordered = List.copyOf(features);
        return (region,r,p) -> {
            boolean placed = false;
            for (var feature : ordered) placed |= feature.place(region,r,p);
            return placed;
        };
    }
}
