package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.LinkedHashMap;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder.Result;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

/** One generator and palette per cache. Result contains immutable columns, WG maps and pending updates. */
public final class TerrainCache<S> {
    private static final int LIMIT = 49;
    private record Entry(int[][] sections, Result result) {}
    private final LinkedHashMap<Chunk,Entry> chunks = new LinkedHashMap<>(LIMIT,0.75f,true);

    Result restore(Chunk chunk, MemoryRegion<S> region) {
        var entry = chunks.get(chunk);
        if (entry == null) return null;
        region.restore(chunk.x(),chunk.z(),entry.sections());
        return entry.result();
    }

    void capture(Chunk chunk, MemoryRegion<S> region, Result result) {
        chunks.put(chunk,new Entry(region.capture(chunk.x(),chunk.z()),result));
        if (chunks.size() > LIMIT) chunks.pollFirstEntry();
    }

    public int size() { return chunks.size(); }
}
