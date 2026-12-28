package net.minecraft.server.level;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** The backing region owns the physical sections and horizontal window. */
public final class WorldGenRegion<S> implements GenerationRegion<S> {
    private final GenerationRegion<S> backing;
    private final HeightRange heights;

    public WorldGenRegion(GenerationRegion<S> backing, HeightRange heights) {
        if (heights.minY() < backing.heights().minY() || heights.endY() > backing.heights().endY())
            throw new IllegalArgumentException("Generation outside physical height");
        this.backing = backing;
        this.heights = heights;
    }

    public HeightRange heights() { return heights; }
    public boolean canWriteChunk(int x, int z) { return backing.canWriteChunk(x,z); }
    public boolean ensureCanWrite(int x, int y, int z) {
        return heights.contains(y) && canWriteChunk(x >> 4,z >> 4);
    }
    public S get(int x, int y, int z) {
        if (!heights.contains(y)) throw new IndexOutOfBoundsException("Read outside generation range at "+y);
        return backing.get(x,y,z);
    }
    public void set(int x, int y, int z, S state) {
        if (!ensureCanWrite(x,y,z)) throw new IndexOutOfBoundsException("Write outside generation window at "+x+","+y+","+z);
        backing.set(x,y,z,state);
    }
}
