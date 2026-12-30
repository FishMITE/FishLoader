package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.IOException;
import java.util.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.NetworkRegistry.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.network.PayloadWire.*;

class PayloadWireTest {
    record Message(String text) implements CustomPacketPayload {
        static final Type<Message> TYPE = new Type<>(Identifier.parse("example:long_channel_name_for_payload"));
        public Type<Message> type() { return TYPE; }
    }
    private static final Identifier ID = Message.TYPE.id();
    private static final Registration<Message> ENTRY = new Registration<>("example", Message.TYPE,
            ByteBufCodecs.IO_STRING_UTF8.map(Message::new, Message::text), "1", false, Direction.SERVERBOUND,
            HandlerThread.MAIN, (msg, ctx) -> {}, HandlerThread.MAIN, null, false);
    private static final Map<Identifier,Registration<?>> ENTRIES = Map.of(ID, ENTRY);

    @Test void negotiation() throws IOException {
        var local = manifest(ENTRIES);
        var frame = decode(hello(OFFER, local), OFFER, null, Set.of(), Map.of());
        assertEquals(Set.of(ID), negotiate(local, frame.manifest()));
        assertThrows(IllegalArgumentException.class, () -> negotiate(local, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> negotiate(Map.of(), local));
        var optional = Map.of(ID, new Channel("2", Direction.SERVERBOUND, true, false));
        assertEquals(Set.of(), negotiate(optional, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> negotiate(local, optional));
        assertThrows(IllegalArgumentException.class, () ->
                negotiate(local, Map.of(ID, new Channel("1", Direction.CLIENTBOUND, true, false))));
        assertThrows(IOException.class, () -> decode(hello(ACCEPT, local), OFFER, null, Set.of(), Map.of()));
    }

    @Test void boundaries() throws IOException {
        var message = new Message("雪");
        byte[] data = encode(ENTRY, message, PacketFlow.SERVERBOUND);
        var copy = decode(data, DATA, PacketFlow.SERVERBOUND, Set.of(ID), ENTRIES).payload();
        assertEquals(message, copy);
        assertNotSame(message, copy);
        assertThrows(IllegalArgumentException.class, () -> encode(ENTRY, new Message("x".repeat(MAX)), PacketFlow.SERVERBOUND));
        assertThrows(IllegalArgumentException.class, () -> decode(data, DATA, PacketFlow.CLIENTBOUND, Set.of(ID), ENTRIES));
        assertThrows(IOException.class, () -> decode(data, DATA, PacketFlow.SERVERBOUND, Set.of(), ENTRIES));
        for (int n : new int[]{0, data.length - 1, data.length + 1, MAX + 1})
            assertThrows(IOException.class, () -> decode(Arrays.copyOf(data, n), DATA, PacketFlow.SERVERBOUND, Set.of(ID), ENTRIES));
    }
}
