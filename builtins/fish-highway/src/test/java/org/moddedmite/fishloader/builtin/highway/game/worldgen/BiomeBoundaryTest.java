package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;

import java.util.List;
import net.minecraft.world.level.biome.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.TerrainCacheTest.*;

class BiomeBoundaryTest {
    @Test void compareAllSectionsBeforeAndAfterEviction() {
        NoiseBiomeResolver<String> source = (x,y,z) -> y < -16 || y >= 80 ? "outside" : x+"/"+y+"/"+z;
        var expected = new BiomeManager<String>((x,y,z) -> source.getNoiseBiome(x,Math.clamp(y,-16,79),z),
                BiomeManager.obfuscateSeed(42));
        var region = new MemoryRegion<>(HEIGHTS,-1,-1,0,0,BiomeSourceBindingTest.STATES);
        var pipeline = new TerrainCacheTest().pipeline(region,source,List.of());
        pipeline.request(List.of(TARGET),ChunkScheduler.Stage.BIOMES);
        for (int pass=0;pass<2;pass++) {
            for (int x=-16;x<0;x++) for (int z=-16;z<0;z++) for (int y=-64;y<320;y++)
                assertEquals(expected.getBiome(x,y,z),pipeline.biome(x,y,z));
            pipeline.clearBiomeCaches();
        }
    }
}
