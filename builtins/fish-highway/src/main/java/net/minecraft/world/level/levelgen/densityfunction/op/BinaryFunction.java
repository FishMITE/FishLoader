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

public record BinaryFunction(Type type, DensityFunction left, DensityFunction right) implements DensityFunction {
    public enum Type { ADD, SUB, MUL, DIV, MIN, MAX }

    public BinaryFunction {
        Objects.requireNonNull(type);
        Objects.requireNonNull(left);
        Objects.requireNonNull(right);
    }

    @Override
    public int domainAxes() {
        return this.left.domainAxes() | this.right.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction l = rule.rewrite(this.left);
        DensityFunction r = rule.rewrite(this.right);
        return (l == this.left && r == this.right) ? this : new BinaryFunction(this.type, l, r);
    }

    @Override
    public float sampleValue(SamplerContext c, int x, int y, int z) {
        float a = this.left.sampleValue(c, x, y, z);
        if (this.type == Type.MUL || this.type == Type.DIV) {
            boolean constantLeft = this.left instanceof Leaf(Constant ignored);
            if (!constantLeft && this.right instanceof Leaf(Constant(float b))) {
                return a * (this.type == Type.DIV ? 1 / b : b);
            }
            if (!constantLeft && a == 0) return 0;
        }
        float b = this.right.sampleValue(c, x, y, z);
        return apply(this.type, a, b);
    }

    private static float apply(Type type, float a, float b) {
        return switch (type) {
            case ADD -> a + b;
            case SUB -> a - b;
            case MUL -> a * b;
            case DIV -> a / b;
            case MIN -> Math.min(a, b);
            case MAX -> Math.max(a, b);
        };
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        Type op = this.type;
        boolean constantLeft = this.left instanceof Leaf(Constant ignored);
        if ((op == Type.MUL || op == Type.DIV) && !constantLeft && this.right instanceof Leaf(Constant(float constantB))) {
            CompiledSampler l = context.compile(this.left);
            float factor = op == Type.DIV ? 1 / constantB : constantB;
            return new CompiledSampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                    l.sampleVolume(ctx, outputBuffer, volume);
                    float[] out = outputBuffer.asArrayUnsafe();
                    int size = volume.size();
                    for (int i = 0; i < size; i++) {
                        out[i] *= factor;
                    }
                }

                @Override
                public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                    return l.sampleValue(ctx, blockX, blockY, blockZ) * factor;
                }
            };
        }
        CompiledSampler l = context.compile(this.left);
        CompiledSampler r = context.compile(this.right);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int size = volume.size();
                l.sampleVolume(ctx, outputBuffer, volume);
                float[] out = outputBuffer.asArrayUnsafe();
                if ((op == Type.MUL || op == Type.DIV) && !constantLeft) {
                    boolean anyNonZero = false;
                    for (int i = 0; i < size; i++) {
                        if (out[i] != 0) {
                            anyNonZero = true;
                            break;
                        }
                    }
                    if (!anyNonZero) {
                        return;
                    }
                }
                try (ScopedDensityBuffer rightBuf = ctx.acquireBuffer(volume)) {
                    r.sampleVolume(ctx, rightBuf, volume);
                    float[] rv = rightBuf.asArrayUnsafe();
                    switch (op) {
                        case ADD -> { for (int i = 0; i < size; i++) out[i] += rv[i]; }
                        case SUB -> { for (int i = 0; i < size; i++) out[i] -= rv[i]; }
                        case MUL -> {
                            if (constantLeft) {
                                for (int i = 0; i < size; i++) out[i] *= rv[i];
                            } else {
                                for (int i = 0; i < size; i++) {
                                    float a = out[i];
                                    out[i] = a == 0 ? 0 : a * rv[i];
                                }
                            }
                        }
                        case DIV -> {
                            if (constantLeft) {
                                for (int i = 0; i < size; i++) out[i] /= rv[i];
                            } else {
                                for (int i = 0; i < size; i++) {
                                    float a = out[i];
                                    out[i] = a == 0 ? 0 : a / rv[i];
                                }
                            }
                        }
                        case MIN -> { for (int i = 0; i < size; i++) out[i] = Math.min(out[i], rv[i]); }
                        case MAX -> { for (int i = 0; i < size; i++) out[i] = Math.max(out[i], rv[i]); }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                float a = l.sampleValue(ctx, blockX, blockY, blockZ);
                if ((op == Type.MUL || op == Type.DIV) && !constantLeft && a == 0) {
                    return 0;
                }
                return apply(op, a, r.sampleValue(ctx, blockX, blockY, blockZ));
            }
        };
    }
}
