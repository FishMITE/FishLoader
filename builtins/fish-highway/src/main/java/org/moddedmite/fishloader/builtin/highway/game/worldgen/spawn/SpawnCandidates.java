package org.moddedmite.fishloader.builtin.highway.game.worldgen.spawn;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

/** Pure queries. The caller supplies climate fitness, surface validity and species rules. */
public final class SpawnCandidates {
    private SpawnCandidates() {}

    public static Optional<Pos> origin(Collection<Pos> positions, ToDoubleFunction<Pos> fitness) {
        return positions.stream().min(Comparator.comparingDouble(fitness)
                .thenComparingDouble(p -> Math.hypot(p.x(),p.z())));
    }

    public static List<Pos> initial(long seed, Chunk chunk, Heightmap surface, HeightRange range,
                                    int attempts, Predicate<Pos> allowed) {
        if (attempts < 0) throw new IllegalArgumentException("Negative attempts");
        var random = new WorldgenRandom(WorldgenRandom.Algorithm.XOROSHIRO.newInstance(0));
        random.setDecorationSeed(seed,chunk.x()*16,chunk.z()*16);
        var positions = new LinkedHashSet<Pos>();
        for (int i = 0; i < attempts; i++) {
            int x = chunk.x()*16+random.nextInt(16), z = chunk.z()*16+random.nextInt(16);
            var p = new Pos(x,surface.getFirstAvailable(x,z),z);
            if (range.contains(p.y()) && allowed.test(p)) positions.add(p);
        }
        return List.copyOf(positions);
    }
}
