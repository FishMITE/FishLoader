package net.minecraft.world.level.levelgen.densityfunction;

import java.util.Arrays;

/** Contiguous float buffer backing volume-batched density evaluation. */
public class DensityBuffer {
    protected final float[] values;
    protected int size;

    protected DensityBuffer(int size) {
        this(new float[size], size);
    }

    private DensityBuffer(float[] values, int size) {
        this.values = values;
        this.size = size;
    }

    public static DensityBuffer createUnpooled(int size) {
        return new DensityBuffer(size);
    }

    public static DensityBuffer wrap(float[] values, int size) {
        if (size < 0 || size > values.length) {
            throw new IllegalArgumentException("Invalid slice size " + size + " for array length " + values.length);
        }
        return new DensityBuffer(values, size);
    }

    public DensityBuffer slice(int size) {
        if (size > this.size) {
            throw new IllegalArgumentException(size + " larger than maximum " + this.size);
        }
        return new DensityBuffer(this.values, size);
    }

    public void set(int index, float value) {
        this.values[index] = value;
    }

    public void setRange(int index, int size, float value) {
        Arrays.fill(this.values, index, index + size, value);
    }

    public void addTo(int index, float value) {
        this.values[index] += value;
    }

    public float get(int index) {
        return this.values[index];
    }

    public void fill(float value) {
        Arrays.fill(this.values, 0, this.size, value);
    }

    public void copyFrom(DensityBuffer other) {
        if (this.size != other.size) {
            throw new IllegalArgumentException("Cannot copy from buffer with size=" + other.size + ", expected " + this.size);
        }
        System.arraycopy(other.values, 0, this.values, 0, this.size);
    }

    public void copyFrom(DensityBuffer other, int fromIndex, int toIndex, int length) {
        if (fromIndex < 0 || fromIndex + length > other.size) {
            throw new IllegalArgumentException("Cannot copy " + length + " values from " + fromIndex + " in buffer with size=" + other.size);
        }
        if (toIndex < 0 || toIndex + length > this.size) {
            throw new IllegalArgumentException("Cannot copy " + length + " values to " + toIndex + " in buffer with size=" + this.size);
        }
        System.arraycopy(other.values, fromIndex, this.values, toIndex, length);
    }

    public int capacity() {
        return this.values.length;
    }

    public int size() {
        return this.size;
    }

    public float[] asArrayUnsafe() {
        return this.values;
    }
}
