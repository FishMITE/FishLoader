package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import net.minecraft.world.level.chunk.*;
import java.util.*;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.junit.jupiter.api.Test;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex.Box;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.*;
import static org.junit.jupiter.api.Assertions.*;

class ProtoChunkTest {
    private static final ProtoChunk.Tags<int[]> TAGS = new ProtoChunk.Tags<>() {
        public int[] copy(int[] tag) { return tag.clone(); }
        public Pos position(int[] tag) { return new Pos(tag[0],tag[1],tag[2]); }
    };
    private static final int[] Y = {-64,-1,0,255,256,319};
    private static final List<Integer> STATES = List.of(0,1,2,3,4,5,70000);

    private static class Markers implements ChunkGenerator<Integer,String,int[]> {
        int calls;
        boolean fail;
        ChunkAccess<Integer,int[]> retained;
        public HeightRange getHeightAccessor() { return new HeightRange(-64,384); }
        public HeightRange getHeightAccessorForGeneration() { return getHeightAccessor(); }
        public Set<String> possibleBiomes() { return Set.of("above","below"); }
        public String getNoiseBiome(int x,int y,int z) {
            assertTrue(y>=-16 && y<80);
            return y<0 ? "below" : "above";
        }
        public void buildTerrain(int cx,int cz,ChunkAccess<Integer,int[]> out) {
            calls++;
            retained = out;
            for (int i=0;i<Y.length;i++) out.setBlockState(3,Y[i],4,STATES.get(i+1));
            if (fail) throw new IllegalStateException("abort");
            int x=cx*16+3,z=cz*16+4;
            int[] tag = {x,319,z,7};
            out.setBlockEntityNbt(tag);
            out.addEntity(tag);
            tag[3]=8;
            var box = new Box(x,-1,z,x,0,z);
            out.setStartForStructure(new StructureStartData("test:markers","test:span",cx,cz,box,List.of(),0));
            out.addReferenceForStructure("test:span",cx,cz);
            for (int i=0;i<2;i++) {
                out.markPosForPostProcessing(3,-1,4);
                out.getFluidTicks().schedule("test:water",x,-1,z,3,0,1);
                out.getBlockTicks().schedule("test:old",x,0,z,1,0,2);
            }
            out.setBlockState(3,0,4,0);
            out.setBlockState(3,0,4,3);
            assertThrows(IndexOutOfBoundsException.class,() -> out.setBlockState(3,-65,4,1));
            assertThrows(IndexOutOfBoundsException.class,() -> out.setBlockState(3,320,4,1));
            assertThrows(IndexOutOfBoundsException.class,() -> out.setBlockState(16,0,4,1));
            assertThrows(IndexOutOfBoundsException.class,() -> out.addEntity(new int[]{x+16,0,z}));
        }
    }

    @Test void absoluteAndLocalCoordinatesAndDeferredWrites() {
        var source = new Markers();
        for (int cx=-1;cx<=1;cx++) {
            int cz = Math.min(0,cx);
            var chunk = ProtoChunk.generate(source,42,cx,cz,STATES,TAGS);
            int x=cx*16+3,z=cz*16+4;
            for (int i=0;i<Y.length;i++) assertEquals(STATES.get(i+1),chunk.getBlockState(x,Y[i],z));
            assertEquals("below",chunk.getBiome(x,-64,z));
            assertEquals("above",chunk.getBiome(x,319,z));
            assertEquals(List.of(new Pos(x,-1,z)),chunk.postProcessing());
            assertEquals(1,chunk.getFluidTicks().size());
            assertTrue(chunk.getBlockTicks().isEmpty());
            assertEquals(1,chunk.getAllReferences().size());
            assertEquals(1,chunk.getAllStarts().size());
            chunk.entities().getFirst()[3]=9;
            assertEquals(7,chunk.entities().getFirst()[3]);
            assertEquals(7,chunk.blockEntities().get(new Pos(x,319,z))[3]);
            assertThrows(IllegalStateException.class,() -> source.retained.setBlockState(3,319,4,0));
        }
        assertEquals(3,source.calls);
        source.fail = true;
        assertThrows(IllegalStateException.class,() -> ProtoChunk.generate(source,42,0,0,STATES,TAGS));
        assertThrows(IllegalStateException.class,() -> source.retained.setBlockState(0,0,0,0));
    }
}
