package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.util.*;
import net.minecraft.NBTTagCompound;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk.Reference;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex.Box;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StructureStorage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StructurePersistenceTest {
    private static final HeightRange RANGE = new HeightRange(-64,384);
    private static final Box SPAN = new Box(15,-1,0,16,5,4);
    private static final StructureStartData START = new StructureStartData("test:a","test:bridge",0,0,SPAN,
            List.of(new StructureStartData.Piece("test:room",SPAN,"test:pool")),2);

    @Test void oneOwnerAndClippedReferences() {
        var owner = new StructureStorage(List.of(START),List.of(new Reference("test:bridge",0,0)));
        var neighbor = new StructureStorage(List.of(),owner.references());
        for (var record : List.of(owner,neighbor)) {
            int x = record==owner ? 0 : 1;
            var root = new NBTTagCompound();
            record.validate("test:a",x,0,RANGE).write(root);
            assertEquals(record,StructureStorage.read(root,"test:a",x,0,RANGE));
        }
        assertThrows(RegistrySerializationException.class,() -> owner.validate("test:b",0,0,RANGE));
        assertThrows(RegistrySerializationException.class,() -> neighbor.validate("test:a",9,0,RANGE));
        assertThrows(RegistrySerializationException.class,() ->
                new StructureStorage(List.of(START,START),List.of()).validate("test:a",0,0,RANGE));
    }

    @Test void absentAndSavedEmptyAreDifferent() {
        var generator = new ChunkGenerator<Integer,String,Void>() {
            public HeightRange getHeightAccessor() { return RANGE; }
            public HeightRange getHeightAccessorForGeneration() { return RANGE; }
            public Set<String> possibleBiomes() { return Set.of("test:plain"); }
            public String getNoiseBiome(int x,int y,int z) { throw new AssertionError(); }
            public void buildTerrain(int x,int z,net.minecraft.world.level.chunk.ChunkAccess<Integer,Void> out) {
                throw new AssertionError("Search generated terrain");
            }
            public List<StructureStartData> createStructures(int x,int z) {
                return x==0 && z==0 ? List.of(START) : List.of();
            }
        };
        ChunkGenerator.StoredStarts absent = (x,z) -> Optional.empty();
        assertEquals(START,generator.findNearestMapStructure(absent,"test:a",START.key(),1,0,1).orElseThrow());
        assertTrue(generator.findNearestMapStructure(absent,"test:a",START.key(),1,0,0).isEmpty());
        assertTrue(generator.findNearestMapStructure((x,z) -> Optional.of(List.of()),"test:a",START.key(),1,0,1).isEmpty());
        assertThrows(IllegalArgumentException.class,() -> generator.findNearestMapStructure(absent,"test:b",START.key(),1,0,1));
    }
}
