package net.minecraft.world.level.levelgen.feature;

import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record DiskFeature<S>(TerrainStateSampler<S> stateProvider, TerrainPredicate<S> target,
                             int minRadius, int maxRadius, int halfHeight) implements Feature<S> {
    public DiskFeature {
        Objects.requireNonNull(stateProvider);
        Objects.requireNonNull(target);
        if (minRadius < 0 || maxRadius < minRadius || maxRadius > 16 || halfHeight < 0 || halfHeight > 4) {
            throw new IllegalArgumentException("Invalid disk settings");
        }
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        int radius = this.minRadius == this.maxRadius
                ? this.minRadius : random.nextIntBetweenInclusive(this.minRadius, this.maxRadius);
        int minY = origin.y() - this.halfHeight;
        int maxY = origin.y() + this.halfHeight;
        boolean placed = false;
        for (int x = origin.x() - radius; x <= origin.x() + radius; x++) {
            int dx = x - origin.x();
            for (int z = origin.z() - radius; z <= origin.z() + radius; z++) {
                int dz = z - origin.z();
                if (dx * dx + dz * dz > radius * radius) continue;
                for (int y = maxY; y >= minY; y--) {
                    Pos p = new Pos(x, y, z);
                    if (!p.writable(region) || !this.target.test(region, p)) continue;
                    region.set(x, y, z, this.stateProvider.getState(region, random, p));
                    placed = true;
                }
            }
        }
        return placed;
    }
}
