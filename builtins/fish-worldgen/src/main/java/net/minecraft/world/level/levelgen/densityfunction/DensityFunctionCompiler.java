package net.minecraft.world.level.levelgen.densityfunction;

import java.util.Objects;

public record DensityFunctionCompiler(SamplerContext.Inputs inputs, boolean enableCaches) {
    public DensityFunctionCompiler { Objects.requireNonNull(inputs); }
    public DensityFunctionCompiler() { this(SamplerContext.Inputs.EMPTY, true); }

    public DensitySampler getSampler(DensityFunction function) {
        if (function instanceof DensityFunction.Leaf leaf) return leaf.sampler();
        return new DensitySampler() {
            @Override public float sampleValue(int x, int y, int z) {
                return function.sampleValue(new SamplerContext(inputs, enableCaches ? 1 : 0), x,y,z);
            }

            @Override public void sampleVolume(DensityVolume volume, float[] output) {
                if (output.length < volume.size()) throw new IllegalArgumentException("Output buffer too small");
                var context = new SamplerContext(inputs, enableCaches ? 4096 : 0);
                int i = 0;
                for (int x = 0; x < volume.sizeX(); x++) {
                    for (int z = 0; z < volume.sizeZ(); z++) {
                        for (int y = 0; y < volume.sizeY(); y++) {
                            output[i++] = function.sampleValue(context, volume.blockX(x), volume.blockY(y), volume.blockZ(z));
                        }
                    }
                }
            }
        };
    }
}
