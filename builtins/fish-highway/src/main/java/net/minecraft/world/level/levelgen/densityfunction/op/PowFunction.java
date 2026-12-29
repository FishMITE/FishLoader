package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record PowFunction(DensityFunction base, DensityFunction exponent) implements DensityFunction {
    public PowFunction {
        Objects.requireNonNull(base);
        Objects.requireNonNull(exponent);
    }

    @Override
    public int domainAxes() {
        return this.base.domainAxes() | this.exponent.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction b = rule.rewrite(this.base);
        DensityFunction e = rule.rewrite(this.exponent);
        return (b == this.base && e == this.exponent) ? this : new PowFunction(b, e);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return (float) Math.pow(this.base.sampleValue(context, x, y, z), this.exponent.sampleValue(context, x, y, z));
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler b = context.compile(this.base);
        CompiledSampler e = context.compile(this.exponent);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int size = volume.size();
                try (ScopedDensityBuffer expBuf = ctx.acquireBuffer(volume)) {
                    b.sampleVolume(ctx, outputBuffer, volume);
                    e.sampleVolume(ctx, expBuf, volume);
                    float[] out = outputBuffer.asArrayUnsafe();
                    float[] ev = expBuf.asArrayUnsafe();
                    for (int i = 0; i < size; i++) {
                        out[i] = (float) Math.pow(out[i], ev[i]);
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return (float) Math.pow(b.sampleValue(ctx, blockX, blockY, blockZ), e.sampleValue(ctx, blockX, blockY, blockZ));
            }
        };
    }
}
