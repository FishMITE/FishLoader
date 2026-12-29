package net.minecraft.world.level.levelgen.densityfunction;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.op.CacheFunction;

/** A node in a seed-resolved graph. The evaluation context belongs to one query. */
@FunctionalInterface
public interface DensityFunction {
    int AXIS_X = 1;
    int AXIS_Y = 2;
    int AXIS_Z = 4;
    int NO_AXES = 0;
    int ALL_AXES = AXIS_X | AXIS_Y | AXIS_Z;

    static int axesFrom(DensityFunctions.Axis axis) {
        return switch (axis) {
            case X -> AXIS_X;
            case Y -> AXIS_Y;
            case Z -> AXIS_Z;
        };
    }

    float sampleValue(SamplerContext context, int x, int y, int z);

    default int domainAxes() {
        return ALL_AXES;
    }

    default DensityFunction rewriteChildren(DfRewriteRule rule) {
        return this;
    }

    default CompiledSampler compileSampler(CompileContext context) {
        DensityFunction self = this;
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                CompiledSampler.sampleVolumeNaive(ctx, outputBuffer, volume, this);
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return self.sampleValue(ctx, blockX, blockY, blockZ);
            }
        };
    }

    /** Compilation context exposing recursive optimized node compilation. */
    @FunctionalInterface
    interface CompileContext {
        CompiledSampler compile(DensityFunction function);
    }

    record Leaf(DensitySampler sampler) implements DensityFunction {
        public Leaf {
            Objects.requireNonNull(sampler);
        }

        @Override
        public int domainAxes() {
            if (this.sampler instanceof DensityFunctions.Constant) {
                return NO_AXES;
            }
            if (this.sampler instanceof DensityFunctions.Gradient gradient) {
                return axesFrom(gradient.axis());
            }
            return ALL_AXES;
        }

        @Override
        public float sampleValue(SamplerContext context, int x, int y, int z) {
            return this.sampler.sampleValue(x, y, z);
        }

        @Override
        public CompiledSampler compileSampler(CompileContext context) {
            if (this.sampler instanceof DensityFunctions.Constant(float value)) {
                return new CompiledSampler() {
                    @Override
                    public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                        outputBuffer.fill(value);
                    }

                    @Override
                    public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                        return value;
                    }
                };
            }
            if (this.sampler instanceof DensityFunctions.Gradient gradient) {
                return new CompiledSampler() {
                    @Override
                    public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                        int sx = volume.sizeX(), sy = volume.sizeY(), sz = volume.sizeZ();
                        switch (gradient.axis()) {
                            case Y -> {
                                float[] col = new float[sy];
                                for (int y = 0; y < sy; y++) {
                                    col[y] = gradient.sampleValue(0, volume.blockY(y), 0);
                                }
                                float[] out = outputBuffer.asArrayUnsafe();
                                int total = volume.size();
                                for (int i = 0; i < total; i += sy) {
                                    System.arraycopy(col, 0, out, i, sy);
                                }
                            }
                            case Z -> {
                                int idx = 0;
                                float[] vals = new float[sz];
                                for (int z = 0; z < sz; z++) {
                                    vals[z] = gradient.sampleValue(0, 0, volume.blockZ(z));
                                }
                                for (int x = 0; x < sx; x++) {
                                    for (int z = 0; z < sz; z++) {
                                        outputBuffer.setRange(idx, sy, vals[z]);
                                        idx += sy;
                                    }
                                }
                            }
                            case X -> {
                                int plane = sz * sy;
                                int idx = 0;
                                for (int x = 0; x < sx; x++) {
                                    outputBuffer.setRange(idx, plane, gradient.sampleValue(volume.blockX(x), 0, 0));
                                    idx += plane;
                                }
                            }
                        }
                    }

                    @Override
                    public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                        return gradient.sampleValue(blockX, blockY, blockZ);
                    }
                };
            }
            DensitySampler leafSampler = this.sampler;
            return new CompiledSampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                    if (outputBuffer.size() == volume.size()) {
                        leafSampler.sampleVolume(volume, outputBuffer.asArrayUnsafe());
                    } else {
                        float[] tmp = leafSampler.sampleVolume(volume);
                        System.arraycopy(tmp, 0, outputBuffer.asArrayUnsafe(), 0, volume.size());
                    }
                }

                @Override
                public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                    return leafSampler.sampleValue(blockX, blockY, blockZ);
                }
            };
        }
    }

    default DensityFunction cached() {
        return new CacheFunction(this);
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
