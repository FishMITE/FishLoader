package net.minecraft.world.level.levelgen.feature;

import net.minecraft.util.RandomSource;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

/** Isolated placements share the vein generator's ordered replacement rules. */
public record ScatteredOreFeature<S>(OreFeature<S> ore) implements Feature<S> {
    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        int count = random.nextInt(ore.size() + 1);
        boolean placed = false;
        for (int i = 0; i < count; i++) {
            int spread = Math.min(i, 7);
            int dx = offset(random, spread);
            int dy = offset(random, spread);
            int dz = offset(random, spread);
            Pos p = origin.offset(dx, dy, dz);
            if (p.writable(region)) placed |= ore.replace(region, random, p);
        }
        return placed;
    }

    private static int offset(RandomSource random, int maxDistance) {
        return Math.round((random.nextFloat() - random.nextFloat()) * maxDistance);
    }
}
