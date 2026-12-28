package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;

import org.junit.jupiter.api.Test;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import static org.junit.jupiter.api.Assertions.*;

class LightAndEntityTest {
    private final HeightRange range = new HeightRange(-64,384);

    @Test void bucketUsesFloorAndClampsAtPhysicalEnds() {
        assertEquals(0,ExtendedChunk.bucket(range,-100));
        assertEquals(3,ExtendedChunk.bucket(range,-0.01));
        assertEquals(4,ExtendedChunk.bucket(range,0));
        assertEquals(19,ExtendedChunk.bucket(range,255.99));
        assertEquals(20,ExtendedChunk.bucket(range,256));
        assertEquals(23,ExtendedChunk.bucket(range,320));
    }

    @Test void propagationCrossesSectionsAndStopsAtOpaqueBlocks() {
        for (int y : new int[]{-1,255}) {
            var engine = new LevelLightEngine(range,new int[][]{{-1,1,-1,-1},{0,-1,-1,-1}});
            for (int i=0;i<range.height()*512;i++) engine.set(i,0,0,0);
            engine.set(engine.index(0,15,y,8),0,15,0);
            engine.set(engine.index(1,0,y,8),15,0,0);
            engine.propagate(false);
            assertEquals(0,engine.brightness(engine.index(1,0,y,8),false));
            assertEquals(13,engine.brightness(engine.index(1,0,y+1,8),false));
            assertEquals(11,engine.brightness(engine.index(1,1,y,8),false));
            assertEquals(0,engine.brightness(engine.index(1,0,y+1,8),true));
        }
    }
}
