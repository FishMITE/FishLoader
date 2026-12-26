package org.moddedmite.fishloader.builtin.worldgen.game;

import java.util.LinkedHashMap;
import org.moddedmite.fishloader.builtin.worldgen.game.ChunkScheduler.Chunk;

/** Owned by one generator. Only undecorated terrain is reusable. No live game chunks are retained. */
public final class TerrainCache<S> {
    private static final int LIMIT = 49;
    private final LinkedHashMap<Chunk,int[][]> chunks = new LinkedHashMap<>(LIMIT,0.75f,true);

    boolean restore(Chunk chunk, MemoryRegion<S> region) {
        var sections = chunks.get(chunk);
        if (sections == null) return false;
        region.restore(chunk.x(),chunk.z(),sections);
        return true;
    }

    void capture(Chunk chunk, MemoryRegion<S> region) {
        chunks.put(chunk,region.capture(chunk.x(),chunk.z()));
        if (chunks.size() > LIMIT) chunks.pollFirstEntry();
    }

    public int size() { return chunks.size(); }
}
