package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex.*;
import static org.junit.jupiter.api.Assertions.*;

class StructureIndexTest {
    private final Identifier id = Identifier.parse("test:bridge");

    @Test void wholeIncludesGapsAndEdgesOnlyWithinHeight() {
        var reference = new Reference(id, new Box(-17,10,2,19,17,4),
                List.of(new Box(-17,10,2,-16,15,4),new Box(15,13,3,19,17,4)));
        assertEquals(reference, Reference.decode(id, reference.encode()));
        assertTrue(reference.contains(-16,15,4,false));
        assertTrue(reference.contains(19,17,4,false));
        assertFalse(reference.contains(0,12,3,false));
        assertTrue(reference.contains(0,12,3,true));
        assertFalse(reference.contains(0,18,3,true));
        assertFalse(reference.contains(-18,12,3,true));
    }

    @Test void gapOnlyReferencesAndOverlapOrder() {
        var a = new Reference(id,new Box(-16,0,0,32,8,4),List.of());
        var b = new Reference(Identifier.parse("mod:b"),a.bounds(),List.of(a.bounds()));
        assertTrue(a.contains(8,2,2,true));
        assertFalse(a.contains(8,2,2,false));
        assertEquals(List.of(b,a),new StructureIndex(List.of(a,b)).entries());
        assertEquals(List.of(b,a),new StructureIndex(List.of(b,a)).entries());
    }

    @Test void rejectsTruncatedInvertedAndOutlyingBoxes() {
        assertThrows(IllegalArgumentException.class, () -> Reference.decode(id,new int[7]));
        assertThrows(IllegalArgumentException.class, () -> Reference.decode(id,new int[]{9,0,0,0,0,0}));
        assertThrows(IllegalArgumentException.class, () -> Reference.decode(id,new int[]{1,1,1,2,2,2,1,1,1,3,2,2}));
    }
}
