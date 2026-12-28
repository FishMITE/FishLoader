package net.minecraft.world.level.chunk;

import java.util.Set;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Seed-bound generator. Highway runs buildTerrain synchronously on an unpublished chunk. */
public interface ChunkGenerator<S,B,T> {
    default DimensionEnvironment environment() { return DimensionEnvironment.DEFAULT; }
    default double coordinateScale() { return 1.0; }
    HeightRange getHeightAccessor();
    HeightRange getHeightAccessorForGeneration();
    default int getMinY() { return getHeightAccessorForGeneration().minY(); }
    default int getGenDepth() { return getHeightAccessorForGeneration().height(); }
    Set<B> possibleBiomes();
    /** Absolute quart coordinates. */
    B getNoiseBiome(int quartX, int quartY, int quartZ);
    void buildTerrain(int chunkX, int chunkZ, ChunkAccess<S,T> chunk);
}
