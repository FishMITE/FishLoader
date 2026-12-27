package net.minecraft.world.level.levelgen.densityfunction.generator;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.Noise;

public record NoiseFunction(Noise noise, double xzScale, double yScale,
                            DensityFunction shiftX, DensityFunction shiftY, DensityFunction shiftZ) implements DensityFunction {
    @Override public float sampleValue(SamplerContext c, int x, int y, int z) {
        return noise.get(x * xzScale + shiftX.sampleValue(c,x,y,z),
                y * yScale + shiftY.sampleValue(c,x,y,z), z * xzScale + shiftZ.sampleValue(c,x,y,z));
    }
}
