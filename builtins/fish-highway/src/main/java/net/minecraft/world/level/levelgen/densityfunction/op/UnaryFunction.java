package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record UnaryFunction(Type type, DensityFunction input) implements DensityFunction {
    public enum Type { ABS, SQUARE, CUBE, SQRT, HALF_NEGATIVE, QUARTER_NEGATIVE, RECIPROCAL, NEGATE, SQUEEZE, LOG, SIGN }

    public UnaryFunction {
        Objects.requireNonNull(type);
        Objects.requireNonNull(input);
    }

    @Override
    public int domainAxes() {
        return this.input.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction in = rule.rewrite(this.input);
        return in == this.input ? this : new UnaryFunction(this.type, in);
    }

    private static float apply(Type type, float v) {
        return switch (type) {
            case ABS -> Math.abs(v);
            case SQUARE -> v * v;
            case CUBE -> v * v * v;
            case SQRT -> (float) Math.sqrt(v);
            case HALF_NEGATIVE -> v > 0 ? v : v * 0.5f;
            case QUARTER_NEGATIVE -> v > 0 ? v : v * 0.25f;
            case RECIPROCAL -> 1 / v;
            case NEGATE -> -v;
            case SQUEEZE -> {
                float t = Math.clamp(v, -1, 1);
                yield t / 2 - t * t * t / 24;
            }
            case LOG -> (float) Math.log(v);
            case SIGN -> Math.signum(v);
        };
    }

    @Override
    public float sampleValue(SamplerContext c, int x, int y, int z) {
        return apply(this.type, this.input.sampleValue(c, x, y, z));
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        Type op = this.type;
        CompiledSampler in = context.compile(this.input);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                in.sampleVolume(ctx, outputBuffer, volume);
                float[] out = outputBuffer.asArrayUnsafe();
                int size = volume.size();
                switch (op) {
                    case ABS -> { for (int i = 0; i < size; i++) out[i] = Math.abs(out[i]); }
                    case SQUARE -> { for (int i = 0; i < size; i++) { float v = out[i]; out[i] = v * v; } }
                    case CUBE -> { for (int i = 0; i < size; i++) { float v = out[i]; out[i] = v * v * v; } }
                    case SQRT -> { for (int i = 0; i < size; i++) out[i] = (float) Math.sqrt(out[i]); }
                    case HALF_NEGATIVE -> { for (int i = 0; i < size; i++) { float v = out[i]; out[i] = v > 0 ? v : v * 0.5f; } }
                    case QUARTER_NEGATIVE -> { for (int i = 0; i < size; i++) { float v = out[i]; out[i] = v > 0 ? v : v * 0.25f; } }
                    case RECIPROCAL -> { for (int i = 0; i < size; i++) out[i] = 1 / out[i]; }
                    case NEGATE -> { for (int i = 0; i < size; i++) out[i] = -out[i]; }
                    case SQUEEZE -> {
                        for (int i = 0; i < size; i++) {
                            float t = Math.clamp(out[i], -1, 1);
                            out[i] = t / 2 - t * t * t / 24;
                        }
                    }
                    case LOG -> { for (int i = 0; i < size; i++) out[i] = (float) Math.log(out[i]); }
                    case SIGN -> { for (int i = 0; i < size; i++) out[i] = Math.signum(out[i]); }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return apply(op, in.sampleValue(ctx, blockX, blockY, blockZ));
            }
        };
    }
}
