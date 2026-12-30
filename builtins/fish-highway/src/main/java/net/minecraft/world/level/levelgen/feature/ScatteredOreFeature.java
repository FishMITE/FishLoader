package net.minecraft.world.level.levelgen.feature;

import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

/** Places isolated ore blocks with 26.4 air-exposure discard (no fallback rule cascade). */
public record ScatteredOreFeature<S>(TerrainPredicate<S> target, S ore, int size,
                                     float discardOnAirExposure, TerrainPredicate<S> air) implements Feature<S> {
    public ScatteredOreFeature {
        Objects.requireNonNull(target);
        Objects.requireNonNull(ore);
        if (size < 1 || size > 64 || !(discardOnAirExposure >= 0 && discardOnAirExposure <= 1)) {
            throw new IllegalArgumentException("Invalid scattered_ore settings");
        }
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        int count = random.nextInt(this.size + 1);
        var ctx = PlacementContext.of(region);
        boolean placed = false;
        for (int i = 0; i < count; i++) {
            int spread = Math.min(i, 7);
            int dx = offset(random, spread);
            int dy = offset(random, spread);
            int dz = offset(random, spread);
            Pos p = origin.offset(dx, dy, dz);
            if (!p.writable(region) || !this.target.test(region, p)) continue;
            if (this.discardOnAirExposure > 0
                    && (this.discardOnAirExposure >= 1 || random.nextFloat() < this.discardOnAirExposure)
                    && exposed(region, ctx, p)) {
                continue;
            }
            region.set(p.x(), p.y(), p.z(), this.ore);
            placed = true;
        }
        return placed;
    }

    private static int offset(RandomSource random, int maxDistance) {
        return Math.round((random.nextFloat() - random.nextFloat()) * maxDistance);
    }

    private boolean exposed(GenerationRegion<S> region, PlacementContext<S> ctx, Pos p) {
        for (int d : new int[]{-1, 1}) {
            if (isAirAt(region, ctx, p.offset(d, 0, 0))
                    || isAirAt(region, ctx, p.offset(0, d, 0))
                    || isAirAt(region, ctx, p.offset(0, 0, d))) {
                return true;
            }
        }
        return false;
    }

    private boolean isAirAt(GenerationRegion<S> region, PlacementContext<S> ctx, Pos p) {
        if (!p.writable(region)) return false;
        return this.air != null ? this.air.test(region, p) : ctx.isAir(region.get(p.x(), p.y(), p.z()));
    }
}
