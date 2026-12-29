package net.minecraft.world.level.levelgen.densityfunction.generator;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.Noise;

public sealed interface ShiftNoiseFunction extends DensityFunction
        permits ShiftNoiseFunction.Shift, ShiftNoiseFunction.ShiftA, ShiftNoiseFunction.ShiftB {

    record Shift(Noise noise) implements ShiftNoiseFunction {
        public Shift { Objects.requireNonNull(noise); }

        @Override
        public float sampleValue(SamplerContext c, int x, int y, int z) {
            return this.noise.get(x * 0.25, y * 0.25, z * 0.25) * 4;
        }

        @Override
        public CompiledSampler compileSampler(CompileContext context) {
            Noise n = this.noise;
            return new CompiledSampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                    float[] out = outputBuffer.asArrayUnsafe();
                    int idx = 0;
                    for (int x = 0; x < volume.sizeX(); x++) {
                        double sx = volume.blockX(x) * 0.25;
                        for (int z = 0; z < volume.sizeZ(); z++) {
                            double sz = volume.blockZ(z) * 0.25;
                            for (int y = 0; y < volume.sizeY(); y++) {
                                out[idx++] = n.get(sx, volume.blockY(y) * 0.25, sz) * 4;
                            }
                        }
                    }
                }

                @Override
                public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                    return n.get(blockX * 0.25, blockY * 0.25, blockZ * 0.25) * 4;
                }
            };
        }
    }

    record ShiftA(Noise noise) implements ShiftNoiseFunction {
        public ShiftA { Objects.requireNonNull(noise); }

        @Override
        public int domainAxes() {
            return DensityFunction.AXIS_X | DensityFunction.AXIS_Z;
        }

        @Override
        public float sampleValue(SamplerContext c, int x, int y, int z) {
            return this.noise.get(x * 0.25, 0, z * 0.25) * 4;
        }

        @Override
        public CompiledSampler compileSampler(CompileContext context) {
            Noise n = this.noise;
            return new CompiledSampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                    int sy = volume.sizeY();
                    int idx = 0;
                    for (int x = 0; x < volume.sizeX(); x++) {
                        double sx = volume.blockX(x) * 0.25;
                        for (int z = 0; z < volume.sizeZ(); z++) {
                            float v = n.get(sx, 0, volume.blockZ(z) * 0.25) * 4;
                            outputBuffer.setRange(idx, sy, v);
                            idx += sy;
                        }
                    }
                }

                @Override
                public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                    return n.get(blockX * 0.25, 0, blockZ * 0.25) * 4;
                }
            };
        }
    }

    record ShiftB(Noise noise) implements ShiftNoiseFunction {
        public ShiftB { Objects.requireNonNull(noise); }

        @Override
        public int domainAxes() {
            return DensityFunction.AXIS_X | DensityFunction.AXIS_Z;
        }

        @Override
        public float sampleValue(SamplerContext c, int x, int y, int z) {
            return this.noise.get(z * 0.25, x * 0.25, 0) * 4;
        }

        @Override
        public CompiledSampler compileSampler(CompileContext context) {
            Noise n = this.noise;
            return new CompiledSampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                    int sy = volume.sizeY();
                    int idx = 0;
                    for (int x = 0; x < volume.sizeX(); x++) {
                        double sx = volume.blockX(x) * 0.25;
                        for (int z = 0; z < volume.sizeZ(); z++) {
                            float v = n.get(volume.blockZ(z) * 0.25, sx, 0) * 4;
                            outputBuffer.setRange(idx, sy, v);
                            idx += sy;
                        }
                    }
                }

                @Override
                public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                    return n.get(blockZ * 0.25, blockX * 0.25, 0) * 4;
                }
            };
        }
    }
}
