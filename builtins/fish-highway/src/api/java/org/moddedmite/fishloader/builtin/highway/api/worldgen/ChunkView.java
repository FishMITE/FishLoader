package org.moddedmite.fishloader.builtin.highway.api.worldgen;

import net.minecraft.world.level.LevelHeightAccessor;
import java.util.List;
import java.util.Objects;

/** Read-only view of a loaded chunk. Absolute block coordinates. Invalid after save close. */
public interface ChunkView<S,B> extends LevelHeightAccessor {
    enum Status { AVAILABLE, UNLOADED, OUT_OF_HEIGHT, UNSUPPORTED }

    record Result<V>(Status status, V value) {
        public Result {
            Objects.requireNonNull(status);
            if ((status == Status.AVAILABLE) != (value != null))
                throw new IllegalArgumentException("Only available results carry values");
        }
    }

    /** A save-scoped lookup must never load, generate or wait for a chunk. */
    @FunctionalInterface
    interface Source<S,B> {
        Result<ChunkView<S,B>> getChunkNow(int chunkX, int chunkZ);
    }

    /** Air is an available state. */
    Result<S> getBlockState(int x, int y, int z);
    /** Exact three-dimensional lookup. A 2D projection is unsupported. */
    Result<B> getBiome(int x, int y, int z);
    /** First free Y for the requested heightmap. */
    Result<Integer> getHeight(String type, int x, int z);
    Result<List<StructureStartData>> getAllStarts();
}
