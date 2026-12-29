package net.minecraft.world.level.levelgen.densityfunction.op.upscale;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public final class UpscaleFunction implements DensityFunction {
    private static final Upscaler.Cache UPSCALER_CACHE = new Upscaler.Cache();

    public enum Mode {
        NEAREST_NEIGHBOR(0, 0, true),
        INTERPOLATE_LINEAR(0, 1, true),
        INTERPOLATE_COSINE(0, 1, true),
        INTERPOLATE_CUBIC(1, 2, true),
        B_SPLINE_CUBIC(1, 2, false);

        final int samplesBefore;
        final int samplesAfter;
        final boolean exactValueOnVertex;

        Mode(int samplesBefore, int samplesAfter, boolean exactValueOnVertex) {
            this.samplesBefore = samplesBefore;
            this.samplesAfter = samplesAfter;
            this.exactValueOnVertex = exactValueOnVertex;
        }

        public int sampleCount() {
            return this.samplesBefore + this.samplesAfter + 1;
        }
    }

    public record Axis(Mode mode, int cellSize) {
        public Axis {
            if (cellSize < 1 || cellSize > 64) throw new IllegalArgumentException("cell_size outside [1,64]");
            Objects.requireNonNull(mode);
        }

        Upscaler.AxisPlan planUpsample(int outputMinBlock, int outputSize, int outputStepBlocks) {
            if (outputSize == 1) {
                outputStepBlocks = this.cellSize;
            }
            int outputMaxBlock = outputMinBlock + (outputSize - 1) * outputStepBlocks;
            boolean minVertexAligned = Math.floorMod(outputMinBlock, this.cellSize) == 0;
            boolean maxVertexAligned = Math.floorMod(outputMaxBlock, this.cellSize) == 0;
            boolean cellDividesOutput = Math.floorMod(outputStepBlocks, this.cellSize) == 0;
            if (cellDividesOutput && minVertexAligned && this.mode.exactValueOnVertex) {
                return Upscaler.AxisPlan.exactlyAligned(outputMinBlock, outputSize, outputStepBlocks);
            }
            if (Math.floorMod(this.cellSize, outputStepBlocks) != 0) {
                return null;
            }

            int minCell = Math.floorDiv(outputMinBlock, this.cellSize);
            int maxCell = Math.floorDiv(outputMaxBlock, this.cellSize);
            int minSampleCell = minCell - this.mode.samplesBefore;
            int maxSampleCell = maxCell + Math.max(this.mode.samplesAfter - (this.mode.exactValueOnVertex && maxVertexAligned ? 1 : 0), 0);
            int minCellBlockRelative = minCell * this.cellSize - outputMinBlock;
            int minCellOutput;
            int cellSizeOutput;
            if (outputStepBlocks != 1 && outputSize != 1) {
                if (Math.floorMod(minCellBlockRelative, outputStepBlocks) != 0) {
                    return null;
                }
                minCellOutput = minCellBlockRelative / outputStepBlocks;
                cellSizeOutput = this.cellSize / outputStepBlocks;
            } else {
                minCellOutput = minCellBlockRelative;
                cellSizeOutput = this.cellSize;
            }

            return new Upscaler.AxisPlan(
                    this.mode,
                    false,
                    maxSampleCell - minSampleCell + 1,
                    minSampleCell * this.cellSize,
                    this.cellSize,
                    maxCell - minCell + 1,
                    minCellOutput,
                    cellSizeOutput);
        }
    }

    private final DensityFunction input;
    private final Axis x;
    private final Axis y;
    private final Axis z;

    public UpscaleFunction(DensityFunction input, Axis x, Axis y, Axis z) {
        this.input = Objects.requireNonNull(input);
        this.x = Objects.requireNonNull(x);
        this.y = Objects.requireNonNull(y);
        this.z = Objects.requireNonNull(z);
    }

    public DensityFunction input() { return this.input; }
    public Axis x() { return this.x; }
    public Axis y() { return this.y; }
    public Axis z() { return this.z; }

    @Override
    public int domainAxes() {
        return this.input.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction rewritten = rule.rewrite(this.input);
        return rewritten == this.input ? this : new UpscaleFunction(rewritten, this.x, this.y, this.z);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof UpscaleFunction other
                && this.input.equals(other.input)
                && this.x.equals(other.x)
                && this.y.equals(other.y)
                && this.z.equals(other.z);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.input, this.x, this.y, this.z);
    }

    @Override
    public float sampleValue(SamplerContext c, int bx, int by, int bz) {
        Upscaler valueUpscaler = UPSCALER_CACHE.getOrCreate(
                this.x.mode, this.y.mode, this.z.mode, this.x.cellSize, this.y.cellSize, this.z.cellSize);
        return samplePoint(this.input::sampleValue, valueUpscaler, this.x, this.y, this.z, c, bx, by, bz);
    }

    private static float samplePoint(
            DensityFunction input, Upscaler valueUpscaler, Axis ax, Axis ay, Axis az,
            SamplerContext ctx, int blockX, int blockY, int blockZ) {
        int xInCell = Math.floorMod(blockX, ax.cellSize);
        int yInCell = Math.floorMod(blockY, ay.cellSize);
        int zInCell = Math.floorMod(blockZ, az.cellSize);
        if (xInCell == 0 && ax.mode.exactValueOnVertex
                && yInCell == 0 && ay.mode.exactValueOnVertex
                && zInCell == 0 && az.mode.exactValueOnVertex) {
            return input.sampleValue(ctx, blockX, blockY, blockZ);
        }
        int cx = ax.mode.sampleCount(), cy = ay.mode.sampleCount(), cz = az.mode.sampleCount();
        int startX = blockX - xInCell - ax.mode.samplesBefore * ax.cellSize;
        int startY = blockY - yInCell - ay.mode.samplesBefore * ay.cellSize;
        int startZ = blockZ - zInCell - az.mode.samplesBefore * az.cellSize;
        DensityBuffer buf = DensityBuffer.createUnpooled(cx * cy * cz);
        int idx = 0;
        for (int i = 0; i < cx; i++) {
            int wx = startX + i * ax.cellSize;
            for (int k = 0; k < cz; k++) {
                int wz = startZ + k * az.cellSize;
                for (int j = 0; j < cy; j++) {
                    buf.set(idx++, input.sampleValue(ctx, wx, startY + j * ay.cellSize, wz));
                }
            }
        }
        return valueUpscaler.upscaleValue(xInCell, yInCell, zInCell, buf);
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler compiledInput = context.compile(this.input);
        Upscaler valueUpscaler = UPSCALER_CACHE.getOrCreate(
                this.x.mode, this.y.mode, this.z.mode, this.x.cellSize, this.y.cellSize, this.z.cellSize);
        return new Sampler(compiledInput, this.x, this.y, this.z, valueUpscaler);
    }

    private record Sampler(CompiledSampler input, Axis x, Axis y, Axis z, Upscaler valueUpscaler) implements CompiledSampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            Upscaler.AxisPlan px = this.x.planUpsample(volume.minBlockX(), volume.sizeX(), volume.stepBlockX());
            Upscaler.AxisPlan py = this.y.planUpsample(volume.minBlockY(), volume.sizeY(), volume.stepBlockY());
            Upscaler.AxisPlan pz = this.z.planUpsample(volume.minBlockZ(), volume.sizeZ(), volume.stepBlockZ());
            if (px != null && py != null && pz != null) {
                sampleAndUpscale(context, outputBuffer, volume, px, py, pz);
            } else {
                sampleAndUpscaleFallback(context, outputBuffer, volume);
            }
        }

        private void sampleAndUpscaleFallback(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            DensityVolume blockVolume = new DensityVolume(
                    (volume.sizeX() - 1) * volume.stepBlockX() + 1,
                    (volume.sizeY() - 1) * volume.stepBlockY() + 1,
                    (volume.sizeZ() - 1) * volume.stepBlockZ() + 1,
                    volume.minBlockX(), volume.minBlockY(), volume.minBlockZ(),
                    1, 1, 1);
            try (ScopedDensityBuffer blockBuffer = context.acquireBuffer(blockVolume)) {
                sampleAndUpscale(
                        context,
                        blockBuffer,
                        blockVolume,
                        Objects.requireNonNull(this.x.planUpsample(blockVolume.minBlockX(), blockVolume.sizeX(), 1)),
                        Objects.requireNonNull(this.y.planUpsample(blockVolume.minBlockY(), blockVolume.sizeY(), 1)),
                        Objects.requireNonNull(this.z.planUpsample(blockVolume.minBlockZ(), blockVolume.sizeZ(), 1)));
                for (int ix = 0; ix < volume.sizeX(); ix++) {
                    for (int iz = 0; iz < volume.sizeZ(); iz++) {
                        for (int iy = 0; iy < volume.sizeY(); iy++) {
                            float value = blockBuffer.get(blockVolume.indexUnchecked(
                                    ix * volume.stepBlockX(), iy * volume.stepBlockY(), iz * volume.stepBlockZ()));
                            outputBuffer.set(volume.indexUnchecked(ix, iy, iz), value);
                        }
                    }
                }
            }
        }

        private void sampleAndUpscale(
                SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume,
                Upscaler.AxisPlan px, Upscaler.AxisPlan py, Upscaler.AxisPlan pz) {
            if (px.exactlyAligned() && py.exactlyAligned() && pz.exactlyAligned()) {
                this.input.sampleVolume(context, outputBuffer, volume);
                return;
            }
            DensityVolume cellVolume = new DensityVolume(
                    px.cellSampleCount(), py.cellSampleCount(), pz.cellSampleCount(),
                    px.cellSampleMinBlock(), py.cellSampleMinBlock(), pz.cellSampleMinBlock(),
                    px.cellSampleStep(), py.cellSampleStep(), pz.cellSampleStep());
            try (ScopedDensityBuffer cellBuffer = context.acquireBuffer(cellVolume)) {
                this.input.sampleVolume(context, cellBuffer, cellVolume);
                Upscaler.upscale(UPSCALER_CACHE, px, py, pz, outputBuffer, volume, cellBuffer, cellVolume);
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            int xInCell = Math.floorMod(blockX, this.x.cellSize);
            int yInCell = Math.floorMod(blockY, this.y.cellSize);
            int zInCell = Math.floorMod(blockZ, this.z.cellSize);
            if (xInCell == 0 && this.x.mode.exactValueOnVertex
                    && yInCell == 0 && this.y.mode.exactValueOnVertex
                    && zInCell == 0 && this.z.mode.exactValueOnVertex) {
                return this.input.sampleValue(context, blockX, blockY, blockZ);
            }
            DensityVolume volume = new DensityVolume(
                    this.x.mode.sampleCount(), this.y.mode.sampleCount(), this.z.mode.sampleCount(),
                    blockX - xInCell - this.x.mode.samplesBefore * this.x.cellSize,
                    blockY - yInCell - this.y.mode.samplesBefore * this.y.cellSize,
                    blockZ - zInCell - this.z.mode.samplesBefore * this.z.cellSize,
                    this.x.cellSize, this.y.cellSize, this.z.cellSize);
            try (ScopedDensityBuffer inputBuffer = context.acquireBuffer(volume)) {
                this.input.sampleVolume(context, inputBuffer, volume);
                return this.valueUpscaler.upscaleValue(xInCell, yInCell, zInCell, inputBuffer);
            }
        }
    }
}
