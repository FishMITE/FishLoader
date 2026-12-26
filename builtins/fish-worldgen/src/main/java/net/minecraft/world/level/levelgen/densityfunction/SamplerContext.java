package net.minecraft.world.level.levelgen.densityfunction;

import java.util.IdentityHashMap;
import java.util.Objects;

public final class SamplerContext {
    @FunctionalInterface public interface Blender {
        float blend(int x, int y, int z, float density);
    }

    public record Inputs(DensitySampler alpha, DensitySampler offset, DensitySampler beardifier, Blender blender) {
        public static final Inputs EMPTY = new Inputs((x,y,z) -> 1, (x,y,z) -> 0, (x,y,z) -> 0, (x,y,z,d) -> d);
        public Inputs {
            Objects.requireNonNull(alpha);
            Objects.requireNonNull(offset);
            Objects.requireNonNull(beardifier);
            Objects.requireNonNull(blender);
        }
    }

    private final Inputs inputs;
    private final int slots;
    private final IdentityHashMap<DensityFunction, Buffer> cache = new IdentityHashMap<>();

    SamplerContext(Inputs inputs, int slots) {
        this.inputs = inputs;
        this.slots = slots;
    }

    public Inputs inputs() { return inputs; }

    // A collision only evicts an entry. Compare all three absolute coordinates before reusing a value.
    float cached(DensityFunction node, int x, int y, int z) {
        if (slots == 0) return node.sampleValue(this, x,y,z);
        Buffer b = cache.computeIfAbsent(node, ignored -> new Buffer(slots));
        int index = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & (slots - 1);
        if (!b.valid[index] || b.x[index] != x || b.y[index] != y || b.z[index] != z) {
            b.values[index] = node.sampleValue(this, x,y,z);
            b.x[index] = x;
            b.y[index] = y;
            b.z[index] = z;
            b.valid[index] = true;
        }
        return b.values[index];
    }

    private record Buffer(int[] x, int[] y, int[] z, boolean[] valid, float[] values) {
        Buffer(int size) { this(new int[size], new int[size], new int[size], new boolean[size], new float[size]); }
    }
}
