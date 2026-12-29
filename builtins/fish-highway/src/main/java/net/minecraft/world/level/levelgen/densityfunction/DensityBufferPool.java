package net.minecraft.world.level.levelgen.densityfunction;

import java.util.ArrayList;
import java.util.List;

/** Thread-local best-fit float buffer pool aligned to 26.4 DensityBufferPool. */
public class DensityBufferPool implements DensityBufferArena {
    private static final int BUFFER_SIZE_INCREMENT = 16;
    private static final int MAX_REUSE_SIZE_FACTOR = 2;
    private final int maxAge;
    private final List<ScopedDensityBuffer> buffers = new ArrayList<>();

    public DensityBufferPool(int maxAge) {
        this.maxAge = maxAge;
    }

    private static int roundUp(int value, int increment) {
        int remainder = value % increment;
        return remainder == 0 ? value : value + (increment - remainder);
    }

    @Override
    public ScopedDensityBuffer acquire(int size) {
        int roundedMinSize = Math.max(BUFFER_SIZE_INCREMENT, roundUp(size, BUFFER_SIZE_INCREMENT));
        int maxCapacity = roundedMinSize > Integer.MAX_VALUE / MAX_REUSE_SIZE_FACTOR
                ? Integer.MAX_VALUE
                : roundedMinSize * MAX_REUSE_SIZE_FACTOR;
        ScopedDensityBuffer buffer = this.tryTakeBest(roundedMinSize, maxCapacity);
        if (buffer == null) {
            return new ScopedDensityBuffer(this, roundedMinSize, size);
        }
        buffer.restore(size);
        return buffer;
    }

    private ScopedDensityBuffer tryTakeBest(int minCapacity, int maxCapacity) {
        int bestIndex = -1;
        int bestCapacity = maxCapacity == Integer.MAX_VALUE ? Integer.MAX_VALUE : maxCapacity + 1;

        for (int i = this.buffers.size() - 1; i >= 0; i--) {
            int capacity = this.buffers.get(i).capacity();
            if (capacity == minCapacity) {
                return this.buffers.remove(i);
            }
            if (capacity > minCapacity && capacity <= maxCapacity && capacity < bestCapacity) {
                bestIndex = i;
                bestCapacity = capacity;
            }
        }
        return bestIndex == -1 ? null : this.buffers.remove(bestIndex);
    }

    @Override
    public void release(ScopedDensityBuffer buffer) {
        this.buffers.add(buffer);
    }

    public void garbageCollect() {
        this.buffers.removeIf(buffer -> buffer.incrementAge() > this.maxAge);
    }

    public void clear() {
        this.buffers.clear();
    }

    int size() {
        return this.buffers.size();
    }

    public boolean isEmpty() {
        return this.buffers.isEmpty();
    }
}
