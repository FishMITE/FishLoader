package org.moddedmite.fishloader.builtin.worldgen.game;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GeneratedChunkTest {
    private static final List<String> STATES = List.of("air","rock","base","water","lava","plank","brick","dirt");
    private static final ChunkTerrainBuilder.Palette<String> PALETTE = new ChunkTerrainBuilder.Palette<>(
            "air","water","lava","rock",s -> !Set.of("air","water","lava").contains(s),"base"::equals);

    private NoiseBasedChunkGenerator<String> generator(String name,long seed) throws IOException {
        var loader = new WorldgenPacks<String>(Identifier::getPath,DensityTypes::new);
        var snapshot = loader.reload(seed,WorldgenRandom.Algorithm.LEGACY,
                List.of(Path.of(System.getProperty("fish.test.dimensions"))));
        return new NoiseBasedChunkGenerator<>(snapshot,Identifier.parse("probe:"+name),STATES,PALETTE,-8);
    }

    private int[] chunk(NoiseBasedChunkGenerator<String> gen,int cx,int cz) {
        var blocks = new int[65536];
        gen.generate(cx,cz,(x,y,z,state) -> blocks[(z*16+x)*256+y] = STATES.indexOf(state));
        return blocks;
    }

    @Test void orderAndEviction() throws IOException {
        var forward = generator("ridge",196);
        var reverse = generator("ridge",196);
        var left = chunk(forward,0,0);
        assertEquals(25,forward.lastGeneration().orElseThrow().computedChunks());
        var right = chunk(forward,1,0);
        assertEquals(5,forward.lastGeneration().orElseThrow().computedChunks());
        assertArrayEquals(right,chunk(reverse,1,0));
        assertArrayEquals(left,chunk(reverse,0,0));
        assertEquals(1,reverse.lastGeneration().orElseThrow().structureReferences());
        assertEquals(5,left[12]);
        int y = 0;
        while (y<256 && left[(8*16+15)*256+y]!=6) y++;
        assertTrue(y<256);
        assertEquals(6,right[8*16*256+y]);
        var negative = chunk(forward,-1,-1);
        chunk(forward,200,200);
        chunk(forward,-200,-200);
        assertEquals(49,forward.lastGeneration().orElseThrow().cachedChunks());
        assertArrayEquals(negative,chunk(forward,-1,-1));
        assertArrayEquals(left,chunk(forward,0,0));
        assertFalse(Arrays.equals(left,chunk(generator("ridge",197),0,0)));
    }

    @Test void projectionAndFailedWrite() throws IOException {
        var basin = generator("basin",196);
        assertEquals(Identifier.parse("probe:plain"),basin.biome(-1,0));
        assertThrows(IllegalStateException.class,() -> basin.generate(0,0,(x,y,z,s) -> chunk(basin,1,0)));
        var blocks = chunk(basin,0,0);
        assertArrayEquals(chunk(generator("basin",196),0,0),blocks);
        assertEquals(2,blocks[0]);
        assertEquals(3,blocks[47]);
        assertEquals(0,blocks[48]);
    }
}
