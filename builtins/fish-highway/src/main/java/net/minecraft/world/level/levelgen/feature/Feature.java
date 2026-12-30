package net.minecraft.world.level.levelgen.feature;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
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

    static <S> Feature<S> simpleBlock(TerrainStateSampler<S> state) {
        return replace((region,p) -> true,state);
    }

    static <S> Feature<S> replace(TerrainPredicate<S> test, TerrainStateSampler<S> state) {
        return (region,r,p) -> {
            if (!p.writable(region) || !test.test(region,p)) return false;
            region.set(p.x,p.y,p.z,state.getState(region,r,p));
            return true;
        };
    }
}
