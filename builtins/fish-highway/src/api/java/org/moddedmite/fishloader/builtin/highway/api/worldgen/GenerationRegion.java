package org.moddedmite.fishloader.builtin.highway.api.worldgen;

/** Bounded block access. Only canWriteChunk takes chunk coordinates. */
public interface GenerationRegion<S> extends RegionView<S> {
    boolean canWriteChunk(int chunkX, int chunkZ);
    void set(int x, int y, int z, S state);
}
