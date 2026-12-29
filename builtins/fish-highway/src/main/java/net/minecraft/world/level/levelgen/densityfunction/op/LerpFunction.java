package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record LerpFunction(DensityFunction alpha, DensityFunction first, DensityFunction second) implements DensityFunction {
    public LerpFunction {
        Objects.requireNonNull(alpha);
        Objects.requireNonNull(first);
        Objects.requireNonNull(second);
    }

    @Override
    public int domainAxes() {
        return this.alpha.domainAxes() | this.first.domainAxes() | this.second.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction a = rule.rewrite(this.alpha);
        DensityFunction f = rule.rewrite(this.first);
        DensityFunction s = rule.rewrite(this.second);
        return (a == this.alpha && f == this.first && s == this.second) ? this : new LerpFunction(a, f, s);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        float t = this.alpha.sampleValue(context, x, y, z);
        if (t == 1) return this.second.sampleValue(context, x, y, z);
        float a = this.first.sampleValue(context, x, y, z);
        return t == 0 ? a : a + t * (this.second.sampleValue(context, x, y, z) - a);
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler a = context.compile(this.alpha);
        CompiledSampler f = context.compile(this.first);
        CompiledSampler s = context.compile(this.second);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int size = volume.size();
                try (ScopedDensityBuffer alphaBuf = ctx.acquireBuffer(volume)) {
                    a.sampleVolume(ctx, alphaBuf, volume);
                    float[] av = alphaBuf.asArrayUnsafe();
                    boolean allZero = true, allOne = true;
                    for (int i = 0; i < size; i++) {
                        float t = av[i];
                        if (t != 0) allZero = false;
                        if (t != 1) allOne = false;
                        if (!allZero && !allOne) break;
                    }
                    if (allZero) {
                        f.sampleVolume(ctx, outputBuffer, volume);
                        return;
                    }
                    if (allOne) {
                        s.sampleVolume(ctx, outputBuffer, volume);
                        return;
                    }
                    try (ScopedDensityBuffer firstBuf = ctx.acquireBuffer(volume);
                         ScopedDensityBuffer secondBuf = ctx.acquireBuffer(volume)) {
                        f.sampleVolume(ctx, firstBuf, volume);
                        s.sampleVolume(ctx, secondBuf, volume);
                        float[] fv = firstBuf.asArrayUnsafe();
                        float[] sv = secondBuf.asArrayUnsafe();
                        float[] out = outputBuffer.asArrayUnsafe();
                        for (int i = 0; i < size; i++) {
                            float t = av[i];
                            if (t == 1) out[i] = sv[i];
                            else if (t == 0) out[i] = fv[i];
                            else out[i] = fv[i] + t * (sv[i] - fv[i]);
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                float t = a.sampleValue(ctx, blockX, blockY, blockZ);
                if (t == 1) return s.sampleValue(ctx, blockX, blockY, blockZ);
                float v0 = f.sampleValue(ctx, blockX, blockY, blockZ);
                return t == 0 ? v0 : v0 + t * (s.sampleValue(ctx, blockX, blockY, blockZ) - v0);
            }
        };
    }
}
