package net.minecraft.world.level.levelgen.densityfunction.generator;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Constant;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.synth.Noise;

public record NoiseFunction(Noise noise, double xzScale, double yScale,
                            DensityFunction shiftX, DensityFunction shiftY, DensityFunction shiftZ) implements DensityFunction {
    public NoiseFunction {
        Objects.requireNonNull(noise);
        Objects.requireNonNull(shiftX);
        Objects.requireNonNull(shiftY);
        Objects.requireNonNull(shiftZ);
    }

    private static boolean isZero(DensityFunction fn) {
        return fn instanceof Leaf(Constant(float v)) && v == 0;
    }

    @Override
    public int domainAxes() {
        int axes = this.shiftX.domainAxes() | this.shiftY.domainAxes() | this.shiftZ.domainAxes();
        if (this.xzScale != 0) axes |= DensityFunction.AXIS_X | DensityFunction.AXIS_Z;
        if (this.yScale != 0) axes |= DensityFunction.AXIS_Y;
        return axes;
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction sx = rule.rewrite(this.shiftX);
        DensityFunction sy = rule.rewrite(this.shiftY);
        DensityFunction sz = rule.rewrite(this.shiftZ);
        return (sx == this.shiftX && sy == this.shiftY && sz == this.shiftZ)
                ? this : new NoiseFunction(this.noise, this.xzScale, this.yScale, sx, sy, sz);
    }

    @Override
    public float sampleValue(SamplerContext c, int x, int y, int z) {
        return this.noise.get(x * this.xzScale + this.shiftX.sampleValue(c, x, y, z),
                y * this.yScale + this.shiftY.sampleValue(c, x, y, z),
                z * this.xzScale + this.shiftZ.sampleValue(c, x, y, z));
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        Noise n = this.noise;
        double xzs = this.xzScale, ys = this.yScale;
        if (isZero(this.shiftX) && isZero(this.shiftY) && isZero(this.shiftZ)) {
            return new CompiledSampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                    float[] out = outputBuffer.asArrayUnsafe();
                    int idx = 0;
                    for (int x = 0; x < volume.sizeX(); x++) {
                        double wx = volume.blockX(x) * xzs;
                        for (int z = 0; z < volume.sizeZ(); z++) {
                            double wz = volume.blockZ(z) * xzs;
                            for (int y = 0; y < volume.sizeY(); y++) {
                                out[idx++] = n.get(wx, volume.blockY(y) * ys, wz);
                            }
                        }
                    }
                }

                @Override
                public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                    return n.get(blockX * xzs, blockY * ys, blockZ * xzs);
                }
            };
        }
        CompiledSampler sx = context.compile(this.shiftX);
        CompiledSampler sy = context.compile(this.shiftY);
        CompiledSampler sz = context.compile(this.shiftZ);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                try (ScopedDensityBuffer bx = ctx.acquireBuffer(volume);
                     ScopedDensityBuffer by = ctx.acquireBuffer(volume);
                     ScopedDensityBuffer bz = ctx.acquireBuffer(volume)) {
                    sx.sampleVolume(ctx, bx, volume);
                    sy.sampleVolume(ctx, by, volume);
                    sz.sampleVolume(ctx, bz, volume);
                    float[] ox = bx.asArrayUnsafe();
                    float[] oy = by.asArrayUnsafe();
                    float[] oz = bz.asArrayUnsafe();
                    float[] out = outputBuffer.asArrayUnsafe();
                    int idx = 0;
                    for (int x = 0; x < volume.sizeX(); x++) {
                        double wx = volume.blockX(x) * xzs;
                        for (int z = 0; z < volume.sizeZ(); z++) {
                            double wz = volume.blockZ(z) * xzs;
                            for (int y = 0; y < volume.sizeY(); y++) {
                                out[idx] = n.get(wx + ox[idx], volume.blockY(y) * ys + oy[idx], wz + oz[idx]);
                                idx++;
                            }
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return n.get(blockX * xzs + sx.sampleValue(ctx, blockX, blockY, blockZ),
                        blockY * ys + sy.sampleValue(ctx, blockX, blockY, blockZ),
                        blockZ * xzs + sz.sampleValue(ctx, blockX, blockY, blockZ));
            }
        };
    }
}
