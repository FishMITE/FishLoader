package net.minecraft.world.level.levelgen.densityfunction;

import java.util.Arrays;
import java.util.Objects;

public final class SamplerContext {
    private static final int CACHE_SIZE_STEP = 16;

    @FunctionalInterface
    public interface Blender {
        float blend(int x, int y, int z, float density);
    }

    public record Inputs(DensitySampler alpha, DensitySampler offset, DensitySampler beardifier, Blender blender) {
        public static final Inputs EMPTY = new Inputs((x, y, z) -> 1, (x, y, z) -> 0, (x, y, z) -> 0, (x, y, z, d) -> d);

        public Inputs {
            Objects.requireNonNull(alpha);
            Objects.requireNonNull(offset);
            Objects.requireNonNull(beardifier);
            Objects.requireNonNull(blender);
        }
    }

    private final Inputs inputs;
    private final DensityBufferArena bufferArena;
    private CacheCell[] cacheCells;

    public SamplerContext(Inputs inputs, DensityBufferArena bufferArena, boolean enableCaches) {
        this.inputs = Objects.requireNonNull(inputs);
        this.bufferArena = Objects.requireNonNull(bufferArena);
        this.cacheCells = enableCaches ? new CacheCell[0] : null;
    }

    SamplerContext(Inputs inputs, int slots) {
        this(inputs, DensityBufferArena.GLOBAL, slots > 0);
    }

    public Inputs inputs() {
        return this.inputs;
    }

    public ScopedDensityBuffer acquireBuffer(DensityVolume volume) {
        return this.bufferArena.acquire(volume.size());
    }

    private CacheCell getCacheCell(int cacheId) {
        if (this.cacheCells == null) {
            return null;
        }
        int oldSize = this.cacheCells.length;
        if (cacheId >= oldSize) {
            int rem = (cacheId + 1) % CACHE_SIZE_STEP;
            int newSize = rem == 0 ? cacheId + 1 : cacheId + 1 + (CACHE_SIZE_STEP - rem);
            this.cacheCells = Arrays.copyOf(this.cacheCells, newSize);
            for (int i = oldSize; i < newSize; i++) {
                this.cacheCells[i] = new CacheCell();
            }
        }
        return this.cacheCells[cacheId];
    }

    void sampleVolumeCached(int cacheId, CompiledSampler input, DensityBuffer outputBuffer, DensityVolume volume) {
        CacheCell cell = this.getCacheCell(cacheId);
        if (cell == null) {
            input.sampleVolume(this, outputBuffer, volume);
            return;
        }
        if (cell.buffer == null || !volume.equals(cell.volume)) {
            if (cell.buffer != null) {
                cell.buffer.close();
                cell.buffer = null;
            }
            ScopedDensityBuffer computed = this.acquireBuffer(volume);
            try {
                input.sampleVolume(this, computed, volume);
            } catch (Throwable t) {
                computed.close();
                cell.volume = null;
                throw t;
            }
            cell.volume = volume;
            cell.buffer = computed;
        }
        outputBuffer.copyFrom(cell.buffer);
    }

    float sampleValueCached(int cacheId, CompiledSampler input, int blockX, int blockY, int blockZ) {
        CacheCell cell = this.getCacheCell(cacheId);
        if (cell == null) {
            return input.sampleValue(this, blockX, blockY, blockZ);
        }
        if (cell.hasLast && cell.lastX == blockX && cell.lastY == blockY && cell.lastZ == blockZ && !Float.isNaN(cell.value)) {
            return cell.value;
        }
        if (cell.buffer != null && cell.volume != null) {
            int index = cell.volume.indexOfBlock(blockX, blockY, blockZ);
            if (index != DensityVolume.NO_BLOCK) {
                return cell.buffer.get(index);
            }
        }
        float value = input.sampleValue(this, blockX, blockY, blockZ);
        cell.lastX = blockX;
        cell.lastY = blockY;
        cell.lastZ = blockZ;
        cell.hasLast = true;
        cell.value = value;
        return value;
    }

    public void clearCaches() {
        if (this.cacheCells != null) {
            for (CacheCell cell : this.cacheCells) {
                cell.clear();
            }
        }
    }

    private static final class CacheCell {
        private DensityVolume volume;
        private ScopedDensityBuffer buffer;
        private boolean hasLast;
        private int lastX;
        private int lastY;
        private int lastZ;
        private float value = Float.NaN;

        void clear() {
            if (this.buffer != null) {
                this.buffer.close();
                this.buffer = null;
            }
            this.volume = null;
            this.hasLast = false;
            this.value = Float.NaN;
        }
    }
}
