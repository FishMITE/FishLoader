package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public final class IntervalSelectFunction implements DensityFunction {
    private final DensityFunction input;
    private final float[] thresholds;
    private final List<DensityFunction> functions;

    public IntervalSelectFunction(DensityFunction input, float[] thresholds, List<DensityFunction> functions) {
        this.input = Objects.requireNonNull(input);
        this.thresholds = thresholds.clone();
        this.functions = List.copyOf(functions);
        if (this.thresholds.length == 0 || this.functions.size() != this.thresholds.length + 1) {
            throw new IllegalArgumentException("Expected one more functions entry than thresholds");
        }
        for (int i = 1; i < this.thresholds.length; i++) {
            if (this.thresholds[i] < this.thresholds[i - 1]) {
                throw new IllegalArgumentException("Unsorted thresholds");
            }
        }
    }

    public DensityFunction input() { return this.input; }
    public float[] thresholds() { return this.thresholds.clone(); }
    public List<DensityFunction> functions() { return this.functions; }

    @Override
    public int domainAxes() {
        int axes = this.input.domainAxes();
        for (DensityFunction f : this.functions) axes |= f.domainAxes();
        return axes;
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction in = rule.rewrite(this.input);
        boolean changed = in != this.input;
        DensityFunction[] rewritten = new DensityFunction[this.functions.size()];
        for (int i = 0; i < rewritten.length; i++) {
            DensityFunction orig = this.functions.get(i);
            DensityFunction next = rule.rewrite(orig);
            rewritten[i] = next;
            if (next != orig) changed = true;
        }
        return changed ? new IntervalSelectFunction(in, this.thresholds, List.of(rewritten)) : this;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof IntervalSelectFunction other
                && this.input.equals(other.input)
                && Arrays.equals(this.thresholds, other.thresholds)
                && this.functions.equals(other.functions);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * this.input.hashCode() + Arrays.hashCode(this.thresholds)) + this.functions.hashCode();
    }

    private int select(float v) {
        int i = 0;
        while (i < this.thresholds.length && !(v < this.thresholds[i])) i++;
        return i;
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return this.functions.get(select(this.input.sampleValue(context, x, y, z))).sampleValue(context, x, y, z);
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler in = context.compile(this.input);
        float[] limits = this.thresholds;
        CompiledSampler[] options = new CompiledSampler[this.functions.size()];
        for (int i = 0; i < options.length; i++) {
            options[i] = context.compile(this.functions.get(i));
        }
        return new CompiledSampler() {
            private int pick(float v) {
                int i = 0;
                while (i < limits.length && !(v < limits[i])) i++;
                return i;
            }

            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int size = volume.size();
                try (ScopedDensityBuffer inBuf = ctx.acquireBuffer(volume)) {
                    in.sampleVolume(ctx, inBuf, volume);
                    float[] iv = inBuf.asArrayUnsafe();
                    boolean[] used = new boolean[options.length];
                    int usedCount = 0, single = -1;
                    for (int i = 0; i < size; i++) {
                        int k = pick(iv[i]);
                        if (!used[k]) {
                            used[k] = true;
                            usedCount++;
                            single = k;
                        }
                    }
                    if (usedCount == 1) {
                        options[single].sampleVolume(ctx, outputBuffer, volume);
                        return;
                    }
                    float[] out = outputBuffer.asArrayUnsafe();
                    try (ScopedDensityBuffer tmp = ctx.acquireBuffer(volume)) {
                        float[] tv = tmp.asArrayUnsafe();
                        for (int k = 0; k < options.length; k++) {
                            if (!used[k]) continue;
                            options[k].sampleVolume(ctx, tmp, volume);
                            for (int i = 0; i < size; i++) {
                                if (pick(iv[i]) == k) {
                                    out[i] = tv[i];
                                }
                            }
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return options[pick(in.sampleValue(ctx, blockX, blockY, blockZ))].sampleValue(ctx, blockX, blockY, blockZ);
            }
        };
    }
}
