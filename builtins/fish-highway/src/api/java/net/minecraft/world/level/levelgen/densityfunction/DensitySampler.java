package net.minecraft.world.level.levelgen.densityfunction;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** A bound density function. Coordinates are absolute, including for negative chunks. */
@FunctionalInterface
public interface DensitySampler {
    float sampleValue(int x, int y, int z);

    default float[] sampleColumn(int x, int z, HeightRange range) {
        return sampleVolume(new DensityVolume(1, range.height(), 1, x, range.minY(), z));
    }

    default float[] sampleVolume(DensityVolume volume) {
        float[] values = new float[volume.size()];
        sampleVolume(volume, values);
        return values;
    }

    /** The caller owns the output array and may reuse it across calls. */
    default void sampleVolume(DensityVolume volume, float[] values) {
        if (values.length < volume.size()) throw new IllegalArgumentException("Output buffer too small");
        int index = 0;
        for (int x = 0; x < volume.sizeX(); x++) {
            for (int z = 0; z < volume.sizeZ(); z++) {
                for (int y = 0; y < volume.sizeY(); y++) {
                    values[index++] = sampleValue(volume.blockX(x), volume.blockY(y), volume.blockZ(z));
                }
            }
        }
    }
}
