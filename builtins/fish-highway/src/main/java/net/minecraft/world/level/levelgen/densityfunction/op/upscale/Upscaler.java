package net.minecraft.world.level.levelgen.densityfunction.op.upscale;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

public interface Upscaler {
    static void upscale(
            Cache cache,
            AxisPlan x,
            AxisPlan y,
            AxisPlan z,
            DensityBuffer outputBuffer,
            DensityVolume outputVolume,
            DensityBuffer cellBuffer,
            DensityVolume cellVolume) {
        Upscaler upscaler = cache.getOrCreate(x.mode, y.mode, z.mode, x.cellSize, y.cellSize, z.cellSize);
        upscaler.doUpscale(x, y, z, outputBuffer, outputVolume, cellBuffer, cellVolume);
    }

    void doUpscale(
            AxisPlan x,
            AxisPlan y,
            AxisPlan z,
            DensityBuffer outputBuffer,
            DensityVolume outputVolume,
            DensityBuffer cellBuffer,
            DensityVolume cellVolume);

    float upscaleValue(int xInCell, int yInCell, int zInCell, DensityBuffer cellBuffer);

    record AxisPlan(
            UpscaleFunction.Mode mode,
            boolean exactlyAligned,
            int cellSampleCount,
            int cellSampleMinBlock,
            int cellSampleStep,
            int cellOutputCount,
            int minCellOutput,
            int cellSize) {
        public static AxisPlan exactlyAligned(int outputMinBlock, int outputSize, int outputStepBlocks) {
            return new AxisPlan(UpscaleFunction.Mode.NEAREST_NEIGHBOR, true, outputSize, outputMinBlock, outputStepBlocks, outputSize, 0, 1);
        }
    }

    record Parameters(UpscaleFunction.Mode modeX, UpscaleFunction.Mode modeY, UpscaleFunction.Mode modeZ,
                      int cellSizeX, int cellSizeY, int cellSizeZ) {}

    final class Cache {
        private final ConcurrentMap<Parameters, Upscaler> cache = new ConcurrentHashMap<>();

        public Upscaler getOrCreate(
                UpscaleFunction.Mode modeX, UpscaleFunction.Mode modeY, UpscaleFunction.Mode modeZ,
                int cellSizeX, int cellSizeY, int cellSizeZ) {
            Parameters parameters = new Parameters(modeX, modeY, modeZ, cellSizeX, cellSizeY, cellSizeZ);
            return this.cache.computeIfAbsent(parameters, PolymorphicUpscaler::new);
        }
    }

    sealed interface Coefficients permits Coefficients.Nearest, Coefficients.Vertex, Coefficients.Linear, Coefficients.Cubic {
        Coefficients NEAREST_NEIGHBOR = new Nearest();

        static Coefficients[] computeTable(int cellSize, UpscaleFunction.Mode mode) {
            Coefficients[] table = new Coefficients[cellSize];
            for (int i = 0; i < cellSize; i++) {
                if (i == 0 && mode.exactValueOnVertex) {
                    table[i] = mode == UpscaleFunction.Mode.NEAREST_NEIGHBOR ? NEAREST_NEIGHBOR : new Vertex(mode.samplesBefore);
                } else {
                    table[i] = compute(mode, (float) i / cellSize);
                }
            }
            return table;
        }

        static Coefficients compute(UpscaleFunction.Mode mode, float t) {
            return switch (mode) {
                case NEAREST_NEIGHBOR -> NEAREST_NEIGHBOR;
                case INTERPOLATE_LINEAR -> new Linear(1.0f - t, t);
                case INTERPOLATE_COSINE -> {
                    // Reproduce Mth.cos's quantized sine table without loading the game.
                    double units = 10430.378350470453;
                    int i = (int) ((float) Math.PI * t * units + 16384.5) & 65535;
                    float a = -((float) Math.sin(i / units) - 1.0f) / 2.0f;
                    yield new Linear(1.0f - a, a);
                }
                case INTERPOLATE_CUBIC -> {
                    float t2 = t * t, t3 = t2 * t;
                    yield new Cubic(
                            -0.5f * t3 + t2 - 0.5f * t,
                            1.5f * t3 - 2.5f * t2 + 1.0f,
                            -1.5f * t3 + 2.0f * t2 + 0.5f * t,
                            0.5f * t3 - 0.5f * t2);
                }
                case B_SPLINE_CUBIC -> {
                    float t2 = t * t, t3 = t2 * t, u = 1.0f - t;
                    yield new Cubic(
                            u * u * u / 6.0f,
                            (3.0f * t3 - 6.0f * t2 + 4.0f) / 6.0f,
                            (-3.0f * t3 + 3.0f * t2 + 3.0f * t + 1.0f) / 6.0f,
                            t3 / 6.0f);
                }
            };
        }

        float multiply(float[] samples, int startIndex, int stride);

        record Nearest() implements Coefficients {
            @Override
            public float multiply(float[] samples, int startIndex, int stride) {
                return samples[startIndex];
            }
        }

        record Vertex(int offset) implements Coefficients {
            @Override
            public float multiply(float[] samples, int startIndex, int stride) {
                return samples[startIndex + this.offset * stride];
            }
        }

        record Linear(float c1, float c2) implements Coefficients {
            @Override
            public float multiply(float[] samples, int startIndex, int stride) {
                return this.c1 * samples[startIndex] + this.c2 * samples[startIndex + stride];
            }
        }

        record Cubic(float c1, float c2, float c3, float c4) implements Coefficients {
            @Override
            public float multiply(float[] samples, int startIndex, int stride) {
                return this.c1 * samples[startIndex]
                        + this.c2 * samples[startIndex + stride]
                        + this.c3 * samples[startIndex + 2 * stride]
                        + this.c4 * samples[startIndex + 3 * stride];
            }
        }
    }
}
