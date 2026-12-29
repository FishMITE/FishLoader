package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record CacheFunction(DensityFunction input) implements DensityFunction {
    public CacheFunction {
        Objects.requireNonNull(input);
    }

    @Override
    public int domainAxes() {
        return this.input.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction rewritten = rule.rewrite(this.input);
        return rewritten == this.input ? this : new CacheFunction(rewritten);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return this.input.sampleValue(context, x, y, z);
    }
}
