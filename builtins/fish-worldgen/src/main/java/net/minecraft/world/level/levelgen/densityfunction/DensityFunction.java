package net.minecraft.world.level.levelgen.densityfunction;

import java.util.Objects;

/** A node in a seed-resolved graph. The evaluation context belongs to one query. */
@FunctionalInterface
public interface DensityFunction {
    float sampleValue(SamplerContext context, int x, int y, int z);

    record Leaf(DensitySampler sampler) implements DensityFunction {
        public Leaf { Objects.requireNonNull(sampler); }
        @Override public float sampleValue(SamplerContext context, int x, int y, int z) {
            return sampler.sampleValue(x, y, z);
        }
    }

    default DensityFunction cached() {
        return (c,x,y,z) -> c.cached(this, x,y,z);
    }

    default DensityFunction clamp(float min, float max) { return DensityFunctions.clamp(this, min, max); }
    default DensityFunction abs() { return DensityFunctions.abs(this); }
    default DensityFunction square() { return DensityFunctions.square(this); }
    default DensityFunction cube() { return DensityFunctions.cube(this); }
    default DensityFunction sqrt() { return DensityFunctions.sqrt(this); }
    default DensityFunction halfNegative() { return DensityFunctions.halfNegative(this); }
    default DensityFunction quarterNegative() { return DensityFunctions.quarterNegative(this); }
    default DensityFunction reciprocal() { return DensityFunctions.reciprocal(this); }
    default DensityFunction negate() { return DensityFunctions.negate(this); }
    default DensityFunction squeeze() { return DensityFunctions.squeeze(this); }
    default DensityFunction log() { return DensityFunctions.log(this); }
    default DensityFunction sign() { return DensityFunctions.sign(this); }

    default DensityFunction add(DensityFunction right) { return DensityFunctions.add(this, right); }
    default DensityFunction add(float right) { return add(DensityFunctions.constant(right)); }

    default DensityFunction sub(DensityFunction right) { return DensityFunctions.sub(this, right); }
    default DensityFunction sub(float right) { return sub(DensityFunctions.constant(right)); }

    default DensityFunction mul(DensityFunction right) { return DensityFunctions.mul(this, right); }
    default DensityFunction mul(float right) { return mul(DensityFunctions.constant(right)); }

    default DensityFunction div(DensityFunction right) { return DensityFunctions.div(this, right); }
    default DensityFunction div(float right) { return div(DensityFunctions.constant(right)); }

    default DensityFunction min(DensityFunction right) { return DensityFunctions.min(this, right); }
    default DensityFunction min(float right) { return min(DensityFunctions.constant(right)); }

    default DensityFunction max(DensityFunction right) { return DensityFunctions.max(this, right); }
    default DensityFunction max(float right) { return max(DensityFunctions.constant(right)); }

    default DensityFunction pow(DensityFunction right) { return DensityFunctions.pow(this, right); }
    default DensityFunction pow(float right) { return pow(DensityFunctions.constant(right)); }
}
