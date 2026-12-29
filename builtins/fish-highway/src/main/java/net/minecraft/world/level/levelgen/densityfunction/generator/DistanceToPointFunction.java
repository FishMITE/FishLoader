package net.minecraft.world.level.levelgen.densityfunction.generator;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DistanceMetric;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record DistanceToPointFunction(int x, int y, int z, DistanceMetric metric) implements DensityFunction {
    public DistanceToPointFunction {
        Objects.requireNonNull(metric);
    }

    @Override
    public float sampleValue(SamplerContext c, int bx, int by, int bz) {
        return this.metric.compute(this.x - bx, this.y - by, this.z - bz);
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        int px = this.x, py = this.y, pz = this.z;
        DistanceMetric m = this.metric;
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                float[] out = outputBuffer.asArrayUnsafe();
                int idx = 0;
                for (int ix = 0; ix < volume.sizeX(); ix++) {
                    int dx = px - volume.blockX(ix);
                    for (int iz = 0; iz < volume.sizeZ(); iz++) {
                        int dz = pz - volume.blockZ(iz);
                        for (int iy = 0; iy < volume.sizeY(); iy++) {
                            out[idx++] = m.compute(dx, py - volume.blockY(iy), dz);
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return m.compute(px - blockX, py - blockY, pz - blockZ);
            }
        };
    }
}
