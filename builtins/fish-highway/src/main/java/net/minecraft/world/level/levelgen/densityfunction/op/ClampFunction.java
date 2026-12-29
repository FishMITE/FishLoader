package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record ClampFunction(DensityFunction input, float min, float max) implements DensityFunction {
    public ClampFunction {
        Objects.requireNonNull(input);
        if (min > max) throw new IllegalArgumentException("Inverted clamp");
    }

    @Override
    public int domainAxes() {
        return this.input.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction rewritten = rule.rewrite(this.input);
        return rewritten == this.input ? this : new ClampFunction(rewritten, this.min, this.max);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return Math.clamp(this.input.sampleValue(context, x, y, z), this.min, this.max);
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler in = context.compile(this.input);
        float lo = this.min, hi = this.max;
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                in.sampleVolume(ctx, outputBuffer, volume);
                float[] out = outputBuffer.asArrayUnsafe();
                int size = volume.size();
                for (int i = 0; i < size; i++) {
                    out[i] = Math.clamp(out[i], lo, hi);
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return Math.clamp(in.sampleValue(ctx, blockX, blockY, blockZ), lo, hi);
            }
        };
    }
}
