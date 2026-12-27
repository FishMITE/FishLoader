package org.moddedmite.fishloader.builtin.worldgen.api;

import java.util.Set;

/** Synchronous, single-world generation. Only the requested chunk reaches the host. */
public interface ChunkSource<S,B> {
    interface Writer<S> {
        /** Local x/z and absolute y. The destination starts as air. */
        void set(int x, int y, int z, S state);
        /** Whole bounds followed by intersecting pieces, each minXYZ then maxXYZ, inclusive. */
        default void structure(String id, int[] boxes) {}
    }
    default DimensionEnvironment environment() { return DimensionEnvironment.DEFAULT; }
    default double coordinateScale() { return 1.0; }
    HeightRange heights();
    Set<B> biomes();
    B biome(int blockX, int blockZ);
    void generate(int chunkX, int chunkZ, Writer<S> writer);
}
