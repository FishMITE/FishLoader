package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.util.List;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OperationRecoveryTest {
    @Test void hostQueueKeepsEarliestTickPerPositionInSubTickOrder() {
        var a = new Pos(-1,-1,0);
        var b = new Pos(-1,255,0);
        var first = new GenerationTicks(a,1,5,1,3);
        var second = new GenerationTicks(b,1,5,1,4);
        var pending = List.of(second,new GenerationTicks(a,1,6,0,0),first,first,
                new GenerationTicks(a,1,5,2,0));
        assertEquals(List.of(first,second),GenerationTicks.ordered(pending));
        assertEquals(List.of(first,second),GenerationTicks.ordered(pending.reversed()));
    }
}
