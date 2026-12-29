package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Constant;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record RoundFunction(Type type, DensityFunction input, DensityFunction multiple) implements DensityFunction {
    public enum Type { FLOOR, ROUND, CEIL, TRUNCATE }

    public RoundFunction {
        Objects.requireNonNull(type);
        Objects.requireNonNull(input);
        Objects.requireNonNull(multiple);
    }

    @Override
    public int domainAxes() {
        return this.input.domainAxes() | this.multiple.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction in = rule.rewrite(this.input);
        DensityFunction m = rule.rewrite(this.multiple);
        return (in == this.input && m == this.multiple) ? this : new RoundFunction(this.type, in, m);
    }

    private static float apply(Type type, float v, float m) {
        if (m == 0) return v;
        float units = v / m;
        return m * switch (type) {
            case FLOOR -> (float) Math.floor(units);
            case ROUND -> Math.round(units);
            case CEIL -> (float) Math.ceil(units);
            case TRUNCATE -> (float) (units > 0 ? Math.floor(units) : Math.ceil(units));
        };
    }

    @Override
    public float sampleValue(SamplerContext c, int x, int y, int z) {
        return apply(this.type, this.input.sampleValue(c, x, y, z), this.multiple.sampleValue(c, x, y, z));
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        Type op = this.type;
        CompiledSampler in = context.compile(this.input);
        if (this.multiple instanceof Leaf(Constant(float m))) {
            return new CompiledSampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                    in.sampleVolume(ctx, outputBuffer, volume);
                    if (m == 0) return;
                    float[] out = outputBuffer.asArrayUnsafe();
                    int size = volume.size();
                    for (int i = 0; i < size; i++) {
                        out[i] = apply(op, out[i], m);
                    }
                }

                @Override
                public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                    return apply(op, in.sampleValue(ctx, blockX, blockY, blockZ), m);
                }
            };
        }
        CompiledSampler mult = context.compile(this.multiple);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int size = volume.size();
                try (ScopedDensityBuffer multBuf = ctx.acquireBuffer(volume)) {
                    in.sampleVolume(ctx, outputBuffer, volume);
                    mult.sampleVolume(ctx, multBuf, volume);
                    float[] out = outputBuffer.asArrayUnsafe();
                    float[] mv = multBuf.asArrayUnsafe();
                    for (int i = 0; i < size; i++) {
                        out[i] = apply(op, out[i], mv[i]);
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return apply(op, in.sampleValue(ctx, blockX, blockY, blockZ), mult.sampleValue(ctx, blockX, blockY, blockZ));
            }
        };
    }
}
