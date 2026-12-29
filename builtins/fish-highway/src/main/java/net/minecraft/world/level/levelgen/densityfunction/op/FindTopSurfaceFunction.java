package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record FindTopSurfaceFunction(DensityFunction density, DensityFunction upperBound,
                                     int lowerBound, int cellHeight) implements DensityFunction {
    public FindTopSurfaceFunction {
        Objects.requireNonNull(density);
        Objects.requireNonNull(upperBound);
        if (lowerBound < -4064 || lowerBound > 4062) throw new IllegalArgumentException("Invalid lower_bound");
        if (cellHeight < 1) throw new IllegalArgumentException("Expected positive cell_height");
    }

    @Override
    public int domainAxes() {
        return (this.density.domainAxes() | this.upperBound.domainAxes()) & ~DensityFunction.AXIS_Y;
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction d = rule.rewrite(this.density);
        DensityFunction u = rule.rewrite(this.upperBound);
        return (d == this.density && u == this.upperBound) ? this : new FindTopSurfaceFunction(d, u, this.lowerBound, this.cellHeight);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        int top = (int) Math.floor(this.upperBound.sampleValue(context, x, y, z) / this.cellHeight) * this.cellHeight;
        for (long h = top; h > this.lowerBound; h -= this.cellHeight) {
            if (this.density.sampleValue(context, x, (int) h, z) > 0) return h;
        }
        return this.lowerBound;
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler d = context.compile(this.density);
        CompiledSampler u = context.compile(this.upperBound);
        int lower = this.lowerBound, step = this.cellHeight;
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int sx = volume.sizeX(), sy = volume.sizeY(), sz = volume.sizeZ();
                DensityVolume colVol = new DensityVolume(sx, 1, sz, volume.minBlockX(), 0, volume.minBlockZ(),
                        volume.stepBlockX(), 1, volume.stepBlockZ());
                try (ScopedDensityBuffer upperBuf = ctx.acquireBuffer(colVol)) {
                    u.sampleVolume(ctx, upperBuf, colVol);
                    float[] uv = upperBuf.asArrayUnsafe();
                    int colIdx = 0;
                    int outIdx = 0;
                    for (int x = 0; x < sx; x++) {
                        int worldX = volume.blockX(x);
                        for (int z = 0; z < sz; z++) {
                            int worldZ = volume.blockZ(z);
                            int top = (int) Math.floor(uv[colIdx++] / step) * step;
                            float found = lower;
                            for (long h = top; h > lower; h -= step) {
                                if (d.sampleValue(ctx, worldX, (int) h, worldZ) > 0) {
                                    found = h;
                                    break;
                                }
                            }
                            outputBuffer.setRange(outIdx, sy, found);
                            outIdx += sy;
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                int top = (int) Math.floor(u.sampleValue(ctx, blockX, blockY, blockZ) / step) * step;
                for (long h = top; h > lower; h -= step) {
                    if (d.sampleValue(ctx, blockX, (int) h, blockZ) > 0) return h;
                }
                return lower;
            }
        };
    }
}
