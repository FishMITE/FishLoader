package net.minecraft.world.level.levelgen.densityfunction.generator;

import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public enum SimpleDensityFunction implements DensityFunction {
    BLEND_ALPHA(DensityFunction.AXIS_X | DensityFunction.AXIS_Z),
    BLEND_OFFSET(DensityFunction.AXIS_X | DensityFunction.AXIS_Z),
    BEARDIFIER(DensityFunction.ALL_AXES);

    private final int axes;

    SimpleDensityFunction(int axes) {
        this.axes = axes;
    }

    @Override
    public int domainAxes() {
        return this.axes;
    }

    private DensitySampler select(SamplerContext context) {
        return switch (this) {
            case BLEND_ALPHA -> context.inputs().alpha();
            case BLEND_OFFSET -> context.inputs().offset();
            case BEARDIFIER -> context.inputs().beardifier();
        };
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return select(context).sampleValue(x, y, z);
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        SimpleDensityFunction self = this;
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                DensitySampler sampler = self.select(ctx);
                if (outputBuffer.size() == volume.size()) {
                    sampler.sampleVolume(volume, outputBuffer.asArrayUnsafe());
                } else {
                    float[] tmp = sampler.sampleVolume(volume);
                    System.arraycopy(tmp, 0, outputBuffer.asArrayUnsafe(), 0, volume.size());
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return self.select(ctx).sampleValue(blockX, blockY, blockZ);
            }
        };
    }
}
