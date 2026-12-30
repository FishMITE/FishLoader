package net.minecraft.world.level.levelgen.feature;

import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record SpringFeature<S>(S state, boolean requiresBlockBelow, int rockCount, int holeCount,
                               TerrainPredicate<S> validBlocks) implements Feature<S> {
    public SpringFeature {
        Objects.requireNonNull(state);
        Objects.requireNonNull(validBlocks);
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        if (!origin.writable(region)) return false;
        Pos above = origin.offset(0, 1, 0);
        Pos below = origin.offset(0, -1, 0);
        if (!above.writable(region) || !this.validBlocks.test(region, above)) return false;
        if (this.requiresBlockBelow && (!below.writable(region) || !this.validBlocks.test(region, below))) return false;
        var ctx = PlacementContext.of(region);
        S current = region.get(origin.x(), origin.y(), origin.z());
        if (!ctx.isAir(current) && !this.validBlocks.test(region, origin)) return false;

        int rocks = 0, holes = 0;
        int[][] sides = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : sides) {
            Pos side = origin.offset(d[0], 0, d[1]);
            if (!side.writable(region)) continue;
            if (this.validBlocks.test(region, side)) rocks++;
            else if (ctx.isAir(region.get(side.x(), side.y(), side.z()))) holes++;
        }
        if (below.writable(region)) {
            if (this.validBlocks.test(region, below)) rocks++;
            else if (ctx.isAir(region.get(below.x(), below.y(), below.z()))) holes++;
        }
        if (rocks == this.rockCount && holes == this.holeCount) {
            region.set(origin.x(), origin.y(), origin.z(), this.state);
            return true;
        }
        return false;
    }
}
