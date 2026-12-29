package net.minecraft.world.level.levelgen.densityfunction.op.upscale;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

/**
 * Volume upscaler preserving 26.4's exact X -> Z -> Y separable reduction order
 * and coefficient multiplication for bit-exact parity with point evaluation.
 */
public record PolymorphicUpscaler(
        UpscaleFunction.Mode modeX,
        UpscaleFunction.Mode modeY,
        UpscaleFunction.Mode modeZ,
        int sampleCountX,
        int sampleCountY,
        int sampleCountZ,
        int sampleStrideY,
        int sampleStrideZ,
        int sampleStrideX,
        int cellSizeX,
        int cellSizeY,
        int cellSizeZ,
        Upscaler.Coefficients[] coefficientsX,
        Upscaler.Coefficients[] coefficientsY,
        Upscaler.Coefficients[] coefficientsZ) implements Upscaler {

    public PolymorphicUpscaler(Upscaler.Parameters parameters) {
        int sx = parameters.modeX().sampleCount();
        int sy = parameters.modeY().sampleCount();
        int sz = parameters.modeZ().sampleCount();
        this(
                parameters.modeX(),
                parameters.modeY(),
                parameters.modeZ(),
                sx,
                sy,
                sz,
                1,
                sy,
                sz * sy,
                parameters.cellSizeX(),
                parameters.cellSizeY(),
                parameters.cellSizeZ(),
                Upscaler.Coefficients.computeTable(parameters.cellSizeX(), parameters.modeX()),
                Upscaler.Coefficients.computeTable(parameters.cellSizeY(), parameters.modeY()),
                Upscaler.Coefficients.computeTable(parameters.cellSizeZ(), parameters.modeZ()));
    }

    @Override
    public void doUpscale(
            Upscaler.AxisPlan x,
            Upscaler.AxisPlan y,
            Upscaler.AxisPlan z,
            DensityBuffer outputBuffer,
            DensityVolume outputVolume,
            DensityBuffer cellBuffer,
            DensityVolume cellVolume) {
        if (x.mode() != this.modeX || y.mode() != this.modeY || z.mode() != this.modeZ
                || x.cellSize() != this.cellSizeX || y.cellSize() != this.cellSizeY || z.cellSize() != this.cellSizeZ) {
            throw new IllegalArgumentException("Axis plans " + x + ", " + y + ", " + z + " are not supported for " + this);
        }

        float[] samples = new float[this.sampleCountX * this.sampleCountY * this.sampleCountZ];
        float[] scratchSamplesX = new float[this.sampleStrideX];
        float[] scratchSamplesZ = new float[this.sampleStrideZ];

        int maxCellX = cellVolume.sizeX() - 1;
        int maxCellY = cellVolume.sizeY() - 1;
        int maxCellZ = cellVolume.sizeZ() - 1;

        for (int cellZ = 0; cellZ < z.cellOutputCount(); cellZ++) {
            int cellOutputZ = z.minCellOutput() + cellZ * this.cellSizeZ;

            for (int cellX = 0; cellX < x.cellOutputCount(); cellX++) {
                int cellOutputX = x.minCellOutput() + cellX * this.cellSizeX;

                for (int sampleOffsetX = 0; sampleOffsetX < this.sampleCountX; sampleOffsetX++) {
                    int sampleX = Math.min(cellX + sampleOffsetX, maxCellX);
                    for (int sampleOffsetZ = 0; sampleOffsetZ < this.sampleCountZ; sampleOffsetZ++) {
                        int sampleZ = Math.min(cellZ + sampleOffsetZ, maxCellZ);
                        int baseSampleIndex = sampleOffsetX * this.sampleStrideX + sampleOffsetZ * this.sampleStrideZ;
                        for (int sampleOffsetY = 0; sampleOffsetY < this.sampleCountY; sampleOffsetY++) {
                            int sampleY = Math.min(sampleOffsetY, maxCellY);
                            samples[baseSampleIndex + sampleOffsetY] = cellBuffer.get(cellVolume.indexUnchecked(sampleX, sampleY, sampleZ));
                        }
                    }
                }

                fillCell(outputBuffer, outputVolume, cellOutputX, y.minCellOutput(), cellOutputZ, samples, scratchSamplesX, scratchSamplesZ);

                for (int cellY = 1; cellY < y.cellOutputCount(); cellY++) {
                    int cellOutputY = y.minCellOutput() + cellY * this.cellSizeY;
                    int newSampleOffsetY = this.sampleCountY - 1;
                    int newSampleY = Math.min(cellY + newSampleOffsetY, maxCellY);

                    for (int sampleOffsetX = 0; sampleOffsetX < this.sampleCountX; sampleOffsetX++) {
                        int sampleX = Math.min(cellX + sampleOffsetX, maxCellX);
                        for (int sampleOffsetZ = 0; sampleOffsetZ < this.sampleCountZ; sampleOffsetZ++) {
                            int sampleZ = Math.min(cellZ + sampleOffsetZ, maxCellZ);
                            int baseSampleIndex = sampleOffsetX * this.sampleStrideX + sampleOffsetZ * this.sampleStrideZ;
                            for (int sampleOffsetY = 0; sampleOffsetY < newSampleOffsetY; sampleOffsetY++) {
                                samples[baseSampleIndex + sampleOffsetY] = samples[baseSampleIndex + sampleOffsetY + 1];
                            }
                            samples[baseSampleIndex + newSampleOffsetY] = cellBuffer.get(cellVolume.indexUnchecked(sampleX, newSampleY, sampleZ));
                        }
                    }

                    fillCell(outputBuffer, outputVolume, cellOutputX, cellOutputY, cellOutputZ, samples, scratchSamplesX, scratchSamplesZ);
                }
            }
        }
    }

    private void fillCell(
            DensityBuffer outputBuffer,
            DensityVolume outputVolume,
            int cellOutputX,
            int cellOutputY,
            int cellOutputZ,
            float[] samples,
            float[] scratchSamplesX,
            float[] scratchSamplesZ) {
        int x0 = this.cellSizeX == 1 ? 0 : Math.max(0, -cellOutputX);
        int y0 = this.cellSizeY == 1 ? 0 : Math.max(0, -cellOutputY);
        int z0 = this.cellSizeZ == 1 ? 0 : Math.max(0, -cellOutputZ);
        int x1 = this.cellSizeX == 1 ? 0 : Math.min(this.cellSizeX, outputVolume.sizeX() - cellOutputX) - 1;
        int y1 = this.cellSizeY == 1 ? 0 : Math.min(this.cellSizeY, outputVolume.sizeY() - cellOutputY) - 1;
        int z1 = this.cellSizeZ == 1 ? 0 : Math.min(this.cellSizeZ, outputVolume.sizeZ() - cellOutputZ) - 1;
        int strideX = outputVolume.strideX();
        int strideZ = outputVolume.strideZ();
        int outputIndex = outputVolume.indexUnchecked(cellOutputX + x0, cellOutputY + y0, cellOutputZ + z0);

        for (int x = x0; x <= x1; x++) {
            Upscaler.Coefficients coeffX = this.coefficientsX[x];
            for (int i = 0; i < this.sampleStrideX; i++) {
                scratchSamplesX[i] = coeffX.multiply(samples, i, this.sampleStrideX);
            }
            fillCellZy(outputBuffer, scratchSamplesX, scratchSamplesZ, z0, z1, y0, y1, outputIndex, strideZ);
            outputIndex += strideX;
        }
    }

    private void fillCellZy(
            DensityBuffer outputBuffer,
            float[] samples,
            float[] scratchSamplesZ,
            int z0,
            int z1,
            int y0,
            int y1,
            int outputIndex,
            int strideZ) {
        for (int z = z0; z <= z1; z++) {
            Upscaler.Coefficients coeffZ = this.coefficientsZ[z];
            for (int i = 0; i < this.sampleStrideZ; i++) {
                scratchSamplesZ[i] = coeffZ.multiply(samples, i, this.sampleStrideZ);
            }
            fillCellY(outputBuffer, scratchSamplesZ, y0, y1, outputIndex);
            outputIndex += strideZ;
        }
    }

    private void fillCellY(DensityBuffer outputBuffer, float[] samples, int y0, int y1, int outputIndex) {
        if (this.modeY == UpscaleFunction.Mode.NEAREST_NEIGHBOR) {
            float value = samples[0];
            outputBuffer.setRange(outputIndex, y1 - y0 + 1, value);
        } else {
            for (int y = y0; y <= y1; y++) {
                outputBuffer.set(outputIndex++, this.coefficientsY[y].multiply(samples, 0, this.sampleStrideY));
            }
        }
    }

    @Override
    public float upscaleValue(int xInCell, int yInCell, int zInCell, DensityBuffer cellBuffer) {
        int expected = this.sampleCountX * this.sampleCountY * this.sampleCountZ;
        if (cellBuffer.size() != expected) {
            throw new IllegalArgumentException(
                    "Buffer had wrong size: " + cellBuffer.size() + " for " + this.sampleCountX + "x" + this.sampleCountY + "x" + this.sampleCountZ);
        }
        Upscaler.Coefficients coeffX = this.coefficientsX[xInCell];
        float[] samplesX = new float[this.sampleStrideX];
        float[] raw = cellBuffer.asArrayUnsafe();
        for (int i = 0; i < this.sampleStrideX; i++) {
            samplesX[i] = coeffX.multiply(raw, i, this.sampleStrideX);
        }
        Upscaler.Coefficients coeffZ = this.coefficientsZ[zInCell];
        float[] samplesZ = new float[this.sampleStrideZ];
        for (int i = 0; i < this.sampleStrideZ; i++) {
            samplesZ[i] = coeffZ.multiply(samplesX, i, this.sampleStrideZ);
        }
        return this.coefficientsY[yInCell].multiply(samplesZ, 0, this.sampleStrideY);
    }
}
