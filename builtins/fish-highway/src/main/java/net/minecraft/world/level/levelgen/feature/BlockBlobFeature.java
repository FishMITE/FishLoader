package net.minecraft.world.level.levelgen.feature;

import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record BlockBlobFeature<S>(S state, TerrainPredicate<S> ground) implements Feature<S> {
    public BlockBlobFeature {
        Objects.requireNonNull(state);
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        var ctx = PlacementContext.of(region);
        int y = origin.y();
        while (y > region.heights().minY() + 3) {
            Pos below = new Pos(origin.x(), y - 1, origin.z());
            if (below.writable(region)) {
                boolean match = this.ground != null ? this.ground.test(region, below) : ctx.isSolid(region.get(below.x(), below.y(), below.z()));
                if (match) break;
            }
            y--;
        }
        if (y <= region.heights().minY() + 3) return false;
        Pos cur = new Pos(origin.x(), y, origin.z());
        for (int blob = 0; blob < 3; blob++) {
            int rx = random.nextInt(2);
            int ry = random.nextInt(2);
            int rz = random.nextInt(2);
            float avg = (rx + ry + rz) * 0.333f + 0.5f;
            float avgSq = avg * avg;
            for (int dx = -rx; dx <= rx; dx++) {
                for (int dy = -ry; dy <= ry; dy++) {
                    for (int dz = -rz; dz <= rz; dz++) {
                        if (dx * dx + dy * dy + dz * dz <= avgSq) {
                            Pos p = cur.offset(dx, dy, dz);
                            if (p.writable(region)) {
                                region.set(p.x(), p.y(), p.z(), this.state);
                            }
                        }
                    }
                }
            }
            cur = cur.offset(-1 + random.nextInt(2), -random.nextInt(2), -1 + random.nextInt(2));
        }
        return true;
    }
}
