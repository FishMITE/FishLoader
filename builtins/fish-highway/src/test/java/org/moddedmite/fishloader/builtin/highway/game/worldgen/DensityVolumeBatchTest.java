package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.*;
import net.minecraft.world.level.levelgen.densityfunction.op.*;
import net.minecraft.world.level.levelgen.densityfunction.op.upscale.UpscaleFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DensityVolumeBatchTest {
    private static float hash(int x, int y, int z) {
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        return ((h & 0xffff) / 32768.0f) - 1.0f;
    }

    @Test
    void upscaleMatchesPointEvaluationBitExactlyAcrossAllModes() {
        var base = new DensityFunction.Leaf((x, y, z) -> hash(x, y, z));
        var compiler = new DensityFunctionCompiler();
        var volumes = List.of(
                new DensityVolume(10, 11, 9, -7, -5, -3),
                new DensityVolume(5, 7, 6, -4, 0, 8, 2, 2, 2),
                new DensityVolume(4, 5, 4, -5, -3, 1, 3, 2, 3)); // triggers fallback when step does not divide cellSize

        for (var mode : UpscaleFunction.Mode.values()) {
            var fn = new UpscaleFunction(base,
                    new UpscaleFunction.Axis(mode, 4),
                    new UpscaleFunction.Axis(mode, 4),
                    new UpscaleFunction.Axis(mode, 4));
            var sampler = compiler.getSampler(fn);
            for (var volume : volumes) {
                float[] batched = sampler.sampleVolume(volume);
                for (int ix = 0; ix < volume.sizeX(); ix++) {
                    for (int iz = 0; iz < volume.sizeZ(); iz++) {
                        for (int iy = 0; iy < volume.sizeY(); iy++) {
                            int wx = volume.blockX(ix), wy = volume.blockY(iy), wz = volume.blockZ(iz);
                            float expected = sampler.sampleValue(wx, wy, wz);
                            float actual = batched[volume.index(ix, iy, iz)];
                            assertEquals(Float.floatToRawIntBits(expected), Float.floatToRawIntBits(actual),
                                    () -> mode + " " + volume + " at (" + wx + "," + wy + "," + wz + "): " + expected + " vs " + actual);
                        }
                    }
                }
            }
        }
    }

    @Test
    void nestedUpscaleCacheAndSliceMatchPointEvaluation() {
        var base = new DensityFunction.Leaf((x, y, z) -> hash(x, y, z));
        var inner = new UpscaleFunction(base,
                new UpscaleFunction.Axis(UpscaleFunction.Mode.INTERPOLATE_LINEAR, 4),
                new UpscaleFunction.Axis(UpscaleFunction.Mode.INTERPOLATE_COSINE, 2),
                new UpscaleFunction.Axis(UpscaleFunction.Mode.INTERPOLATE_CUBIC, 4)).cached();
        var sliced = new SliceFunction(DensityFunctions.Axis.Y, 3, base);
        var combined = new LerpFunction(
                new ClampFunction(sliced.mul(0.5f).add(0.5f), 0f, 1f),
                inner,
                new BinaryFunction(BinaryFunction.Type.ADD, inner, DensityFunctions.yClampedGradient(-4, 12, -1f, 1f)));
        var sampler = new DensityFunctionCompiler().getSampler(combined);
        var volume = new DensityVolume(9, 13, 9, -5, -4, -3);
        float[] batched = sampler.sampleVolume(volume);
        for (int ix = 0; ix < volume.sizeX(); ix++) {
            for (int iz = 0; iz < volume.sizeZ(); iz++) {
                for (int iy = 0; iy < volume.sizeY(); iy++) {
                    int wx = volume.blockX(ix), wy = volume.blockY(iy), wz = volume.blockZ(iz);
                    assertEquals(Float.floatToRawIntBits(sampler.sampleValue(wx, wy, wz)),
                            Float.floatToRawIntBits(batched[volume.index(ix, iy, iz)]));
                }
            }
        }
    }

    @Test
    void sliceUniformAxesAndCacheDeduplicationReduceEvaluations() {
        var evals = new AtomicInteger();
        DensityFunction twoD = new DensityFunction() {
            @Override
            public int domainAxes() {
                return DensityFunction.AXIS_X | DensityFunction.AXIS_Z;
            }

            @Override
            public float sampleValue(SamplerContext context, int x, int y, int z) {
                evals.incrementAndGet();
                return hash(x, 0, z);
            }
        };
        var shared = twoD.cached();
        var graph = new BinaryFunction(BinaryFunction.Type.ADD, shared,
                new BinaryFunction(BinaryFunction.Type.MUL, shared, DensityFunctions.yClampedGradient(0, 16, 0f, 1f)));
        var sampler = new DensityFunctionCompiler().getSampler(graph);
        var volume = new DensityVolume(4, 16, 4, 0, 0, 0);
        float[] out = sampler.sampleVolume(volume);
        // 4 x 4 = 16 columns, evaluated once instead of 4 x 16 x 4 x 2 = 512 times.
        assertEquals(16, evals.get());
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) {
                float h = hash(x, 0, z);
                for (int y = 0; y < 16; y++) {
                    float expected = h + h * (y / 16.0f);
                    assertEquals(expected, out[volume.index(x, y, z)]);
                }
            }
        }
    }

    @Test
    void beardifierVolumeMatchesPointEvaluation() {
        var block = new StructureTemplate.Block<>(new Feature.Pos(4, 6, 4), "stone");
        var joint = new StructureTemplate.Connector(new Feature.Pos(6, 7, 5), 0, "a", "b", "pool");
        var piece = new StructureTemplate.Piece<>(List.of(block), List.of(joint), new BoundingBox(2, 5, 2, 7, 9, 8));
        var start = new StructureStart<>("test:struct", 0, 0, 0, true, List.of(piece), List.of());
        var beard = new Beardifier(List.of(start));
        DensitySampler base = (x, y, z) -> hash(x, y, z);
        DensitySampler combined = beard.addTo(base);
        var volume = new DensityVolume(18, 24, 18, -1, 0, -1);
        float[] batched = combined.sampleVolume(volume);
        for (int ix = 0; ix < volume.sizeX(); ix++) {
            for (int iz = 0; iz < volume.sizeZ(); iz++) {
                for (int iy = 0; iy < volume.sizeY(); iy++) {
                    int wx = volume.blockX(ix), wy = volume.blockY(iy), wz = volume.blockZ(iz);
                    assertEquals(Float.floatToRawIntBits(combined.sampleValue(wx, wy, wz)),
                            Float.floatToRawIntBits(batched[volume.index(ix, iy, iz)]));
                }
            }
        }
    }
}
