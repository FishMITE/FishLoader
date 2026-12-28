package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.LinkedHashMap;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder.Result;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

/** Per-generator LRU of undecorated terrain. Access is serialized by the generator. */
public final class TerrainCache<S> {
    private record Entry(int[][] sections, Result result, long bytes) {}
    private final LinkedHashMap<Chunk,Entry> chunks = new LinkedHashMap<>(49,0.75f,true);
    private final int maxEntries;
    private final long maxBytes;
    private long bytes;

    public TerrainCache() { this(49,64L << 20); }

    public TerrainCache(int maxEntries,long maxBytes) {
        if (maxEntries < 0 || maxBytes < 0) throw new IllegalArgumentException("Negative terrain cache budget");
        this.maxEntries = maxEntries;
        this.maxBytes = maxBytes;
    }

    Result restore(Chunk chunk, MemoryRegion<S> region) {
        var entry = chunks.get(chunk);
        if (entry == null) return null;
        region.restore(chunk.x(),chunk.z(),entry.sections());
        return entry.result();
    }

    // Estimate retained storage with 8-byte references. Aquifer samples and palette states are shared.
    private static long estimate(int[][] sections, Result result) {
        long cost = 512L + 2L*256*Integer.BYTES + 8L*sections.length;
        for (var section : sections) if (section != null) cost += 24L + 4L*section.length;
        for (var column : result.base()) cost += 96L + 8L*column.sizeY();
        return cost + 40L*result.updates().size();
    }

    void capture(Chunk chunk, MemoryRegion<S> region, Result result) {
        if (maxEntries == 0 || maxBytes == 0) return;
        var sections = region.capture(chunk.x(),chunk.z());
        long cost = estimate(sections,result);
        var old = chunks.remove(chunk);
        if (old != null) bytes -= old.bytes();
        if (cost > maxBytes) return;
        while (chunks.size() >= maxEntries || bytes > maxBytes-cost)
            bytes -= chunks.pollFirstEntry().getValue().bytes();
        chunks.put(chunk,new Entry(sections,result,cost));
        bytes += cost;
    }

    public int size() { return chunks.size(); }
    public long estimatedBytes() { return bytes; }
}
