package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record DomainWarpFunction(DensityFunction input, DensityFunction offsetX, DensityFunction offsetY,
                                 DensityFunction offsetZ) implements DensityFunction {
    public DomainWarpFunction {
        Objects.requireNonNull(input);
        Objects.requireNonNull(offsetX);
        Objects.requireNonNull(offsetY);
        Objects.requireNonNull(offsetZ);
    }

    @Override
    public int domainAxes() {
        return this.input.domainAxes() | this.offsetX.domainAxes() | this.offsetY.domainAxes() | this.offsetZ.domainAxes();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction in = rule.rewrite(this.input);
        DensityFunction dx = rule.rewrite(this.offsetX);
        DensityFunction dy = rule.rewrite(this.offsetY);
        DensityFunction dz = rule.rewrite(this.offsetZ);
        return (in == this.input && dx == this.offsetX && dy == this.offsetY && dz == this.offsetZ)
                ? this : new DomainWarpFunction(in, dx, dy, dz);
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        return this.input.sampleValue(context,
                x + (int) this.offsetX.sampleValue(context, x, y, z),
                y + (int) this.offsetY.sampleValue(context, x, y, z),
                z + (int) this.offsetZ.sampleValue(context, x, y, z));
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler in = context.compile(this.input);
        CompiledSampler dx = context.compile(this.offsetX);
        CompiledSampler dy = context.compile(this.offsetY);
        CompiledSampler dz = context.compile(this.offsetZ);
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                try (ScopedDensityBuffer bx = ctx.acquireBuffer(volume);
                     ScopedDensityBuffer by = ctx.acquireBuffer(volume);
                     ScopedDensityBuffer bz = ctx.acquireBuffer(volume)) {
                    dx.sampleVolume(ctx, bx, volume);
                    dy.sampleVolume(ctx, by, volume);
                    dz.sampleVolume(ctx, bz, volume);
                    float[] fx = bx.asArrayUnsafe();
                    float[] fy = by.asArrayUnsafe();
                    float[] fz = bz.asArrayUnsafe();
                    float[] out = outputBuffer.asArrayUnsafe();
                    int idx = 0;
                    for (int x = 0; x < volume.sizeX(); x++) {
                        int worldX = volume.blockX(x);
                        for (int z = 0; z < volume.sizeZ(); z++) {
                            int worldZ = volume.blockZ(z);
                            for (int y = 0; y < volume.sizeY(); y++) {
                                int worldY = volume.blockY(y);
                                out[idx] = in.sampleValue(ctx,
                                        worldX + (int) fx[idx],
                                        worldY + (int) fy[idx],
                                        worldZ + (int) fz[idx]);
                                idx++;
                            }
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                return in.sampleValue(ctx,
                        blockX + (int) dx.sampleValue(ctx, blockX, blockY, blockZ),
                        blockY + (int) dy.sampleValue(ctx, blockX, blockY, blockZ),
                        blockZ + (int) dz.sampleValue(ctx, blockX, blockY, blockZ));
            }
        };
    }
}
