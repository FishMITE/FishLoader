package net.minecraft.world.level.chunk;

import java.util.Set;
import java.util.List;
import java.util.Optional;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Seed-bound generator. Highway runs buildTerrain synchronously on an unpublished chunk. */
public interface ChunkGenerator<S,B,T> {
    default DimensionEnvironment environment() { return DimensionEnvironment.DEFAULT; }
    default double coordinateScale() { return 1.0; }
    HeightRange getHeightAccessor();
    HeightRange getHeightAccessorForGeneration();
    default int getSeaLevel() { return 63; }
    default int getMinY() { return getHeightAccessorForGeneration().minY(); }
    default int getGenDepth() { return getHeightAccessorForGeneration().height(); }
    Set<B> possibleBiomes();
    /** Absolute quart coordinates. */
    B getNoiseBiome(int quartX, int quartY, int quartZ);
    /** Pure preview for an absent chunk. Never call buildTerrain or load a neighbor here. */
    default List<StructureStartData> createStructures(int chunkX, int chunkZ) { return List.of(); }

    @FunctionalInterface
    interface StoredStarts {
        /** Empty optional means ungenerated. A stored empty list suppresses prediction. */
        Optional<List<StructureStartData>> checkStructurePresence(int chunkX, int chunkZ);
    }

    /** Radius and origin in chunks. Ties resolve in ascending X, then Z order. */
    default Optional<StructureStartData> findNearestMapStructure(StoredStarts stored, String dimension,
            String key, int cx, int cz, int radius) {
        if (radius < 0 || radius > 32) throw new IllegalArgumentException("Structure search radius");
        StructureStartData best = null;
        int distance = Integer.MAX_VALUE;
        for (int dx=-radius; dx<=radius; dx++) for (int dz=-radius; dz<=radius; dz++) {
            int d = dx*dx + dz*dz;
            if (d >= distance) continue;
            int x = Math.addExact(cx,dx), z = Math.addExact(cz,dz);
            for (var start : stored.checkStructurePresence(x,z).orElseGet(() -> createStructures(x,z))) {
                if (start.chunkX()!=x || start.chunkZ()!=z || !start.dimension().equals(dimension))
                    throw new IllegalArgumentException("Foreign structure start "+start);
                if (start.key().equals(key)) {
                    best = start;
                    distance = d;
                    break;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Schedule the decoration seed for the host once the new chunk is visible to world queries. */
    default void spawnOriginalMobs(int chunkX, int chunkZ, java.util.function.LongConsumer schedule) {}

    void buildTerrain(int chunkX, int chunkZ, ChunkAccess<S,T> chunk);
}
