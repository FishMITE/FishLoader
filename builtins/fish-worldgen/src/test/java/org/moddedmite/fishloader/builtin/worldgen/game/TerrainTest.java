package org.moddedmite.fishloader.builtin.worldgen.game;

import org.junit.jupiter.api.Test;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.moddedmite.fishloader.builtin.worldgen.api.HeightRange;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TerrainTest {
    private enum State { AIR, STONE, WATER }

    @Test
    void handCalculatedChunkAndWaterLevel() {
        var range = new HeightRange(-16, 32);
        var region = new MemoryRegion<>(range, -1, 1, 1, 0, List.of(State.values()));
        var density = new Gradient(Axis.Y, -4, 4, 1, -1);
        var volume = new DensityVolume(16, 32, 16, -16, -16, 16);
        var samples = density.sampleVolume(volume);
        var terrain = new BasicTerrain<>(2, State.STONE, State.WATER, State.AIR);
        assertEquals(BasicTerrain.Cell.SOLID, terrain.classify(Float.MIN_VALUE, -1));
        assertEquals(BasicTerrain.Cell.FLUID, terrain.classify(0, 0));
        assertEquals(BasicTerrain.Cell.AIR, terrain.classify(0, 2));
        terrain.fillChunk(region, -1, 1, density);
        for (int x = -16; x < 0; x++) {
            for (int z = 16; z < 32; z++) {
                for (int y = -16; y < 16; y++) {
                    assertEquals(y < 0 ? State.STONE : y < 2 ? State.WATER : State.AIR, region.get(x, y, z));
                }
            }
        }
        var dry = new MemoryRegion<>(range, -1, 1, 0, 0, List.of(State.values()));
        new BasicTerrain<>(0, State.STONE, State.WATER, State.AIR).fillChunk(dry, -1, 1, density);
        int changed = 0;
        for (int x = -16; x < 0; x++) {
            for (int z = 16; z < 32; z++) {
                for (int y = -16; y < 16; y++) {
                    if (region.get(x, y, z) != dry.get(x, y, z)) {
                        assertTrue(y == 0 || y == 1);
                        assertEquals(State.AIR, dry.get(x, y, z));
                        changed++;
                    }
                }
            }
        }
        assertEquals(512, changed);
        assertArrayEquals(samples, density.sampleVolume(volume));
        assertThrows(IndexOutOfBoundsException.class, () -> terrain.fillChunk(region, 0, 1, density));
    }

    @Test
    void standaloneColumnLeavesNeighborsAlone() {
        var region = new MemoryRegion<>(new HeightRange(-64, 384), -2, 0, 1, 0, List.of(State.values()));
        var terrain = new BasicTerrain<>(2, State.STONE, State.WATER, State.AIR);
        terrain.fillColumn(region, -17, 0, new Constant(1));
        for (int y = -64; y < 320; y++) {
            assertEquals(State.STONE, region.get(-17, y, 0));
            assertEquals(State.AIR, region.get(-18, y, 0));
            assertEquals(State.AIR, region.get(-16, y, 0));
        }
        assertThrows(IndexOutOfBoundsException.class, () -> terrain.fillColumn(region, -16, 0, new Constant(1)));
    }

    @Test
    void sparseSectionsAndIndependentRadii() {
        var range = new HeightRange(-64, 384);
        assertEquals(24, range.sectionCount());
        assertEquals(23, range.sectionIndex(319));
        var unaligned = new HeightRange(-1, 18);
        assertEquals(3, unaligned.sectionCount());
        assertEquals(1, unaligned.sectionIndex(0));
        var region = new MemoryRegion<>(range, 0, 0, 3, 2, List.of(0, 1, 2));
        int[] points = {-17, -16, -1, 0, 15, 16};
        for (int x : points) for (int z : points) for (int y : points) {
            assertEquals(0, region.get(x, y, z));
            region.set(x, y, z, 1);
        }
        for (int x : points) for (int z : points) for (int y : points) {
            assertEquals(1, region.get(x, y, z));
            region.set(x, y, z, 2);
        }
        region.set(-32, -64, -32, 2);
        region.set(47, 319, 47, 1);
        assertEquals(2, region.get(-32, -64, -32));
        assertEquals(1, region.get(47, 319, 47));
        assertEquals(0, region.get(-33, 0, 48));
        assertThrows(IndexOutOfBoundsException.class, () -> region.set(-33, 0, 48, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> region.get(64, 0, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> region.get(0, 320, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> region.set(0, -65, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> region.set(0, 0, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new MemoryRegion<>(range, 0, 0, 0, 1, List.of(0)));
        assertThrows(IllegalArgumentException.class, () -> new MemoryRegion<>(range, 0, 0, 0, 0, List.of(0, 0)));
    }

    @Test
    void stridedNonCubicVolume() {
        DensitySampler sampler = (x, y, z) -> x * 10000 + y * 100 + z;
        var volume = new DensityVolume(3, 5, 2, -19, -2, 15, 3, 4, 5);
        float[] samples = sampler.sampleVolume(volume);
        assertEquals(30, samples.length);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) for (int y = 0; y < 5; y++) {
            assertEquals(x * 10 + z * 5 + y, volume.index(x, y, z));
            assertEquals(sampler.sampleValue(-19 + 3*x, -2 + 4*y, 15 + 5*z), samples[volume.index(x, y, z)]);
        }
        assertThrows(IndexOutOfBoundsException.class, () -> volume.index(0, 5, 0));
        assertThrows(IllegalArgumentException.class, () -> new DensityVolume(1, 1, 1, 0, 0, 0, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new DensityVolume(65536, 65536, 65536, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new DensityVolume(2, 1, 1, Integer.MAX_VALUE, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new HeightRange(Integer.MAX_VALUE, 1));
        assertThrows(IllegalArgumentException.class, () -> new HeightRange(1, 0));
    }

    @Test
    void reversedAxesAndInvalidGenerators() {
        var gradient = new Gradient(Axis.X, 4, -4, 1, -1);
        assertEquals(1f, gradient.sampleValue(5, 0, 0));
        assertEquals(-0.5f, gradient.sampleValue(-2, 0, 0));
        assertEquals(-1f, gradient.sampleValue(-6, 0, 0));
        assertEquals(0.5f, new Gradient(Axis.Z, Tiling.REPEAT, 4, -4, 1, -1).sampleValue(0, 0, -6));
        assertThrows(IllegalArgumentException.class, () -> new Gradient(Axis.Y, 4, 4, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new Constant(Float.NaN));
    }
}
