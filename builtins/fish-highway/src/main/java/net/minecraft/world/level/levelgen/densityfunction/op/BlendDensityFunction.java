package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record BlendDensityFunction(DensityFunction input) implements DensityFunction {
    public BlendDensityFunction {
        Objects.requireNonNull(input);
    }

    @Override
    public int domainAxes() {
        return DensityFunction.ALL_AXES;
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction rewritten = rule.rewrite(this.input);
        return rewritten == this.input ? this : new BlendDensityFunction(rewritten);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return context.inputs().blender().blend(x, y, z, this.input.sampleValue(context, x, y, z));
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler in = context.compile(this.input);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                in.sampleVolume(ctx, outputBuffer, volume);
                SamplerContext.Blender blender = ctx.inputs().blender();
                if (blender == SamplerContext.Inputs.EMPTY.blender()) {
                    return;
                }
                float[] out = outputBuffer.asArrayUnsafe();
                int idx = 0;
                for (int x = 0; x < volume.sizeX(); x++) {
                    int wx = volume.blockX(x);
                    for (int z = 0; z < volume.sizeZ(); z++) {
                        int wz = volume.blockZ(z);
                        for (int y = 0; y < volume.sizeY(); y++) {
                            out[idx] = blender.blend(wx, volume.blockY(y), wz, out[idx]);
                            idx++;
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return ctx.inputs().blender().blend(blockX, blockY, blockZ, in.sampleValue(ctx, blockX, blockY, blockZ));
            }
        };
    }
}
