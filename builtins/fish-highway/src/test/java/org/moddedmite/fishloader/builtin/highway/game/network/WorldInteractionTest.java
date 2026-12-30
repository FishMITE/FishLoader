package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import net.minecraft.network.codec.StreamCodec;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenActions.*;
import java.util.*;
import net.minecraft.core.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorldInteractionTest {
    private final HeightRange range = new HeightRange(-64,384);

    @Test void actionWirePreservesAbsoluteTargetAndRejectsInvalidFlags() throws IOException {
        for (int y : new int[]{-64,-1,0,255,256,319}) for (var intent : Intent.values()) {
            int face = intent==Intent.START || intent==Intent.USE ? 1 : -1;
            var action = new Action(1,2,3,4,5,intent,new BlockPos(-13,y,-12),face,8,"test:tool",intent==Intent.USE);
            var bytes = new ByteArrayOutputStream();
            WorldgenStream.REQUEST.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)),action);
            byte[] frame = bytes.toByteArray();
            assertEquals(action,WorldgenStream.REQUEST.decode(input(frame)));
            frame[frame.length-1] = 2;
            assertThrows(java.io.UncheckedIOException.class,() -> WorldgenStream.REQUEST.decode(input(frame)));
        }
        var pos = new BlockPos(-13,-1,-12);
        assertThrows(IllegalArgumentException.class,() -> new Action(1,2,3,4,5,Intent.START,pos,6,0,"",false));
        assertThrows(IllegalArgumentException.class,() -> new Action(1,2,3,4,5,Intent.USE,pos,0,9,"",false));
        assertThrows(IllegalArgumentException.class,() -> new Action(1,2,3,0,5,Intent.CANCEL,pos,-1,0,"",false));
    }

    private static StreamCodec.IO input(byte[] bytes) {
        return StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    @Test void absoluteSectionsAtBatchThreshold() throws IOException {
        var pos = new BlockPos(-13,-1,-12);
        assertEquals(0x34f,SectionPos.sectionRelativePos(pos));
        assertEquals(3,range.getSectionIndex(SectionPos.of(pos).y()<<4));
        for (int count : new int[]{63,64,65}) {
            var batch = new SectionChanges(-1,-1,range);
            var states = new HashMap<BlockPos,Integer>();
            for (int i=0;i<count;i++) {
                var p = i==0 ? pos : i==1 ? pos.above(256) : new BlockPos(-14,i-64,-12);
                batch.add(p);
                states.put(p,i+1);
            }
            batch.add(pos);
            states.put(pos,0);
            var bytes = batch.encode(states::get);
            assertEquals(states,batch.decode(bytes,Integer::valueOf));
            assertThrows(IllegalArgumentException.class,() -> batch.add(pos.offset(16,0,0)));
            assertThrows(IllegalArgumentException.class,() -> batch.add(pos.below(64)));
            assertThrows(IOException.class,() -> batch.decode(bytes,id -> null));
            bytes[6] |= (byte)0x80;
            assertThrows(IOException.class,() -> batch.decode(bytes,Integer::valueOf));
        }
    }
}
