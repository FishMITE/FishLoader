package net.minecraft.world.level.levelgen.densityfunction;

/** Internal volume-capable sampler contract aligned with Minecraft 26.4 DensitySampler. */
public interface CompiledSampler {
    void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume);

    float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ);

    static void sampleVolumeNaive(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume, CompiledSampler sampler) {
        int index = 0;
        for (int x = 0; x < volume.sizeX(); x++) {
            int blockX = volume.blockX(x);
            for (int z = 0; z < volume.sizeZ(); z++) {
                int blockZ = volume.blockZ(z);
                for (int y = 0; y < volume.sizeY(); y++) {
                    outputBuffer.set(index++, sampler.sampleValue(context, blockX, volume.blockY(y), blockZ));
                }
            }
        }
    }
}
