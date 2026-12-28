package org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain;

import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import java.util.Objects;

/** Global fluid level with local aquifers disabled. Material selection follows density classification. */
public record BasicTerrain<S>(int fluidLevel, S solid, S fluid, S air) {
    public enum Cell { SOLID, FLUID, AIR }

    public BasicTerrain {
        Objects.requireNonNull(solid);
        Objects.requireNonNull(fluid);
        Objects.requireNonNull(air);
    }

    public Cell classify(float density, int y) {
        return density > 0 ? Cell.SOLID : y < fluidLevel ? Cell.FLUID : Cell.AIR;
    }

    public void fillChunk(GenerationRegion<S> region, int chunkX, int chunkZ, DensitySampler sampler) {
        if (!region.canWriteChunk(chunkX, chunkZ)) {
            throw new IndexOutOfBoundsException("TERRAIN cannot write chunk " + chunkX + "," + chunkZ);
        }
        int originX = Math.multiplyExact(chunkX, 16);
        int originZ = Math.multiplyExact(chunkZ, 16);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                fillColumn(region, originX + x, originZ + z, sampler);
            }
        }
    }

    /** Fills a single column at absolute block coordinates. */
    public void fillColumn(GenerationRegion<S> region, int x, int z, DensitySampler sampler) {
        if (!region.canWriteChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16))) {
            throw new IndexOutOfBoundsException("TERRAIN cannot write column " + x + "," + z);
        }
        var range = region.heights();
        for (int y = range.minY(); y < range.endY(); y++) {
            S state = switch (classify(sampler.sampleValue(x, y, z), y)) {
                case SOLID -> solid;
                case FLUID -> fluid;
                case AIR -> air;
            };
            region.set(x, y, z, state);
        }
    }
}
