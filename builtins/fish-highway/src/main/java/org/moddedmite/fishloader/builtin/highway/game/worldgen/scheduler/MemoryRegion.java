package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Single-owner scratch region. State zero is the default for unallocated sections. */
public final class MemoryRegion<S> implements GenerationRegion<S> {
    private record Section(int x, int index, int z) {}

    private final HeightRange heights;
    private final int centerX, centerZ, readRadius, writeRadius;
    private final List<S> states;
    private final Map<S, Integer> indices = new HashMap<>();
    private final Map<Section, int[]> sections = new HashMap<>();

    public MemoryRegion(HeightRange heights, int centerX, int centerZ, int readRadius, int writeRadius,
                        List<S> states) {
        if (writeRadius < 0 || readRadius < writeRadius) throw new IllegalArgumentException("Invalid chunk radii");
        this.heights = Objects.requireNonNull(heights);
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.readRadius = readRadius;
        this.writeRadius = writeRadius;
        this.states = List.copyOf(states);
        if (this.states.isEmpty()) throw new IllegalArgumentException("Missing default state");
        for (int i = 0; i < this.states.size(); i++) {
            if (indices.put(this.states.get(i), i) != null) throw new IllegalArgumentException("Duplicate state at " + i);
        }
    }

    @Override public HeightRange heights() { return heights; }

    public int allocatedSections() { return sections.size(); }

    int[][] capture(int x,int z) {
        int[][] result = new int[heights.sectionCount()][];
        for (int i=0;i<result.length;i++) {
            var data = sections.get(new Section(x,i,z));
            if (data != null) result[i] = data.clone();
        }
        return result;
    }

    void restore(int x,int z,int[][] data) {
        if (data.length != heights.sectionCount()) throw new IllegalArgumentException("Cached section count mismatch");
        for (int i=0;i<data.length;i++) {
            var key = new Section(x,i,z);
            if (data[i] == null) sections.remove(key);
            else sections.put(key,data[i].clone());
        }
    }

    private boolean within(int chunkX, int chunkZ, int radius) {
        return Math.abs((long) chunkX - centerX) <= radius && Math.abs((long) chunkZ - centerZ) <= radius;
    }

    @Override public boolean canWriteChunk(int chunkX, int chunkZ) {
        return within(chunkX, chunkZ, writeRadius);
    }

    private Section section(int x, int y, int z, boolean write) {
        int cx = Math.floorDiv(x, 16);
        int cz = Math.floorDiv(z, 16);
        if (!heights.contains(y) || !within(cx, cz, write ? writeRadius : readRadius)) {
            throw new IndexOutOfBoundsException((write ? "Write" : "Read") + " outside region at " + x + "," + y + "," + z);
        }
        return new Section(cx, heights.sectionIndex(y), cz);
    }

    private static int offset(int x, int y, int z) {
        return ((x & 15) << 8) | ((z & 15) << 4) | (y & 15);
    }

    @Override public S get(int x, int y, int z) {
        int[] data = sections.get(section(x, y, z, false));
        return states.get(data == null ? 0 : data[offset(x, y, z)]);
    }

    @Override public void set(int x, int y, int z, S state) {
        Section key = section(x, y, z, true);
        Integer index = indices.get(state);
        if (index == null) throw new IllegalArgumentException("Unknown state " + state);
        if (index == 0 && !sections.containsKey(key)) return;
        sections.computeIfAbsent(key, ignored -> new int[4096])[offset(x, y, z)] = index;
    }

    // Keep callbacks inside a private window. Copy on commit so retained windows cannot mutate committed state.
    void transaction(int x, int z, int radius, java.util.function.Consumer<GenerationRegion<S>> task) {
        if (!canWriteChunk(x-radius,z-radius) || !canWriteChunk(x+radius,z+radius))
            throw new IndexOutOfBoundsException("Missing writable neighbor");
        var window = new MemoryRegion<>(heights,x,z,radius,radius,states);
        sections.forEach((key,data) -> {
            if (window.canWriteChunk(key.x,key.z)) window.sections.put(key,data.clone());
        });
        task.accept(window);
        window.sections.forEach((key,data) -> sections.put(key,data.clone()));
    }
}
