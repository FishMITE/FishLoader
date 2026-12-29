package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Axis;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record SliceFunction(Axis axis, int coordinate, DensityFunction input) implements DensityFunction {
    public SliceFunction {
        Objects.requireNonNull(axis);
        Objects.requireNonNull(input);
    }

    @Override
    public int domainAxes() {
        return this.input.domainAxes() & ~DensityFunction.axesFrom(this.axis);
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction rewritten = rule.rewrite(this.input);
        return rewritten == this.input ? this : new SliceFunction(this.axis, this.coordinate, rewritten);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return switch (this.axis) {
            case X -> this.input.sampleValue(context, this.coordinate, y, z);
            case Y -> this.input.sampleValue(context, x, this.coordinate, z);
            case Z -> this.input.sampleValue(context, x, y, this.coordinate);
        };
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        if (this.input instanceof SliceFunction(Axis innerAxis, int innerCoordinate, DensityFunction innerInput)
                && ((this.axis == Axis.X && innerAxis == Axis.Z) || (this.axis == Axis.Z && innerAxis == Axis.X))) {
            int x = this.axis == Axis.X ? this.coordinate : innerCoordinate;
            int z = this.axis == Axis.Z ? this.coordinate : innerCoordinate;
            return new XzSampler(context.compile(innerInput), x, z);
        }
        CompiledSampler compiled = context.compile(this.input);
        return switch (this.axis) {
            case X -> new XSampler(compiled, this.coordinate);
            case Y -> new YSampler(compiled, this.coordinate);
            case Z -> new ZSampler(compiled, this.coordinate);
        };
    }

    public record XSampler(CompiledSampler input, int x) implements CompiledSampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            if (volume.sizeX() == 1 && volume.minBlockX() == this.x) {
                this.input.sampleVolume(context, outputBuffer, volume);
                return;
            }
            DensityVolume inputVolume = new DensityVolume(
                    1, volume.sizeY(), volume.sizeZ(),
                    this.x, volume.minBlockY(), volume.minBlockZ(),
                    volume.stepBlockX(), volume.stepBlockY(), volume.stepBlockZ());
            int sliceSize = inputVolume.size();
            this.input.sampleVolume(context, outputBuffer.slice(sliceSize), inputVolume);
            int total = volume.size();
            for (int i = sliceSize; i < total; i += sliceSize) {
                outputBuffer.copyFrom(outputBuffer, 0, i, sliceSize);
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return this.input.sampleValue(context, this.x, blockY, blockZ);
        }
    }

    public record YSampler(CompiledSampler input, int y) implements CompiledSampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            if (volume.sizeY() == 1 && volume.minBlockY() == this.y) {
                this.input.sampleVolume(context, outputBuffer, volume);
                return;
            }
            DensityVolume inputVolume = new DensityVolume(
                    volume.sizeX(), 1, volume.sizeZ(),
                    volume.minBlockX(), this.y, volume.minBlockZ(),
                    volume.stepBlockX(), volume.stepBlockY(), volume.stepBlockZ());
            int sizeY = volume.sizeY();
            try (ScopedDensityBuffer inputBuffer = context.acquireBuffer(inputVolume)) {
                this.input.sampleVolume(context, inputBuffer, inputVolume);
                int cols = inputVolume.size();
                int outIndex = 0;
                for (int i = 0; i < cols; i++) {
                    outputBuffer.setRange(outIndex, sizeY, inputBuffer.get(i));
                    outIndex += sizeY;
                }
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return this.input.sampleValue(context, blockX, this.y, blockZ);
        }
    }

    public record ZSampler(CompiledSampler input, int z) implements CompiledSampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            if (volume.sizeZ() == 1 && volume.minBlockZ() == this.z) {
                this.input.sampleVolume(context, outputBuffer, volume);
                return;
            }
            DensityVolume inputVolume = new DensityVolume(
                    volume.sizeX(), volume.sizeY(), 1,
                    volume.minBlockX(), volume.minBlockY(), this.z,
                    volume.stepBlockX(), volume.stepBlockY(), volume.stepBlockZ());
            int sizeX = volume.sizeX();
            int sizeY = volume.sizeY();
            int sizeZ = volume.sizeZ();
            try (ScopedDensityBuffer inputBuffer = context.acquireBuffer(inputVolume)) {
                this.input.sampleVolume(context, inputBuffer, inputVolume);
                int outIndex = 0;
                for (int x = 0; x < sizeX; x++) {
                    int inIndex = x * sizeY;
                    for (int z = 0; z < sizeZ; z++) {
                        outputBuffer.copyFrom(inputBuffer, inIndex, outIndex, sizeY);
                        outIndex += sizeY;
                    }
                }
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return this.input.sampleValue(context, blockX, blockY, this.z);
        }
    }

    public record XzSampler(CompiledSampler input, int x, int z) implements CompiledSampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            if (volume.sizeX() == 1 && volume.sizeZ() == 1 && volume.minBlockX() == this.x && volume.minBlockZ() == this.z) {
                this.input.sampleVolume(context, outputBuffer, volume);
                return;
            }
            DensityVolume inputVolume = new DensityVolume(
                    1, volume.sizeY(), 1,
                    this.x, volume.minBlockY(), this.z,
                    volume.stepBlockX(), volume.stepBlockY(), volume.stepBlockZ());
            int sizeY = volume.sizeY();
            this.input.sampleVolume(context, outputBuffer.slice(sizeY), inputVolume);
            int total = volume.size();
            for (int i = sizeY; i < total; i += sizeY) {
                outputBuffer.copyFrom(outputBuffer, 0, i, sizeY);
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return this.input.sampleValue(context, this.x, blockY, this.z);
        }
    }
}
