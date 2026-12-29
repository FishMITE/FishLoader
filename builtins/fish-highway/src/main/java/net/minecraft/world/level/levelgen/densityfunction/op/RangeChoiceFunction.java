package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record RangeChoiceFunction(DensityFunction input, float minInclusive, float maxExclusive,
                                  DensityFunction whenInRange, DensityFunction whenOutOfRange) implements DensityFunction {
    public RangeChoiceFunction {
        Objects.requireNonNull(input);
        Objects.requireNonNull(whenInRange);
        Objects.requireNonNull(whenOutOfRange);
    }

    @Override
    public int domainAxes() {
        return this.input.domainAxes() | this.whenInRange.domainAxes() | this.whenOutOfRange.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction in = rule.rewrite(this.input);
        DensityFunction inside = rule.rewrite(this.whenInRange);
        DensityFunction outside = rule.rewrite(this.whenOutOfRange);
        return (in == this.input && inside == this.whenInRange && outside == this.whenOutOfRange)
                ? this : new RangeChoiceFunction(in, this.minInclusive, this.maxExclusive, inside, outside);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        float v = this.input.sampleValue(context, x, y, z);
        return (v >= this.minInclusive && v < this.maxExclusive ? this.whenInRange : this.whenOutOfRange)
                .sampleValue(context, x, y, z);
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler in = context.compile(this.input);
        CompiledSampler inside = context.compile(this.whenInRange);
        CompiledSampler outside = context.compile(this.whenOutOfRange);
        float lo = this.minInclusive, hi = this.maxExclusive;
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int size = volume.size();
                try (ScopedDensityBuffer inBuf = ctx.acquireBuffer(volume)) {
                    in.sampleVolume(ctx, inBuf, volume);
                    float[] iv = inBuf.asArrayUnsafe();
                    boolean anyIn = false, anyOut = false;
                    for (int i = 0; i < size; i++) {
                        float v = iv[i];
                        if (v >= lo && v < hi) anyIn = true;
                        else anyOut = true;
                        if (anyIn && anyOut) break;
                    }
                    if (!anyOut) {
                        inside.sampleVolume(ctx, outputBuffer, volume);
                        return;
                    }
                    if (!anyIn) {
                        outside.sampleVolume(ctx, outputBuffer, volume);
                        return;
                    }
                    try (ScopedDensityBuffer outBuf = ctx.acquireBuffer(volume)) {
                        inside.sampleVolume(ctx, outputBuffer, volume);
                        outside.sampleVolume(ctx, outBuf, volume);
                        float[] out = outputBuffer.asArrayUnsafe();
                        float[] ov = outBuf.asArrayUnsafe();
                        for (int i = 0; i < size; i++) {
                            float v = iv[i];
                            if (!(v >= lo && v < hi)) {
                                out[i] = ov[i];
                            }
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                float v = in.sampleValue(ctx, blockX, blockY, blockZ);
                return (v >= lo && v < hi ? inside : outside).sampleValue(ctx, blockX, blockY, blockZ);
            }
        };
    }
}
