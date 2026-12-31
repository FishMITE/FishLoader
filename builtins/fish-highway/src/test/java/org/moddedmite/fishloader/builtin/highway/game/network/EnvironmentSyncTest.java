package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.clock.ClockNetworkState;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnvironmentSyncTest {
    @Test void fullUpdateAndCorrections() throws IOException {
        var id = Identifier.parse("example:clock");
        for (var full : List.of(true, false)) {
            var state = new ClockNetworkState(-1, .75f, full ? .5f : 0);
            var packet = new EnvironmentSync(-1, full ? "{}" : null, full,
                    full ? List.of(Identifier.parse("minecraft:day")) : List.of(), Map.of(id, state));
            var bytes = new ByteArrayOutputStream();
            EnvironmentSync.CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)), packet);
            var decoded = EnvironmentSync.CODEC.decode(StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
            assertEquals(packet, decoded);
            var clock = new EnvironmentSync.RemoteClock(decoded.clocks().get(id), 10, () -> 13);
            assertEquals(full ? 1 : -1, clock.totalTicks());
            assertEquals(full ? .25f : .75f, clock.partialTick());
            assertEquals(!full, clock.isPaused());
        }
    }
}
