package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.IOException;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static net.minecraft.network.protocol.PacketFlow.*;
import static org.junit.jupiter.api.Assertions.*;

class PayloadPartsTest {
    private final byte[] data = new byte[45000];
    private final PayloadParts parts = new PayloadParts();
    private byte[] first(int id) { return PayloadParts.slice(data, id, 0); }
    private byte[] last(int id) { return PayloadParts.slice(data, id, PayloadParts.advance(0)); }

    @Test void interleaved() throws IOException {
        new Random(35).nextBytes(data);
        assertNull(parts.accept(first(1), CLIENTBOUND, 0));
        byte[] original = data.clone();
        data[0]++;
        assertNull(parts.accept(first(2), CLIENTBOUND, 0));
        assertArrayEquals(data, parts.accept(last(2), CLIENTBOUND, 0));
        assertArrayEquals(original, parts.accept(last(1), CLIENTBOUND, 0));
        assertThrows(IOException.class, () -> parts.accept(first(1), CLIENTBOUND, 0));
    }

    @Test void malformedAndExpired() throws IOException {
        assertThrows(IOException.class, () -> parts.accept(first(1), SERVERBOUND, 0));
        assertThrows(IOException.class, () -> parts.accept(last(1), CLIENTBOUND, 0));
        assertNull(parts.accept(first(1), CLIENTBOUND, 0));
        assertThrows(IOException.class, () -> parts.accept(first(1), CLIENTBOUND, 0));
        assertThrows(IOException.class, () -> parts.accept(last(1), CLIENTBOUND, PayloadParts.TIMEOUT));
        assertNull(parts.accept(first(2), CLIENTBOUND, PayloadParts.TIMEOUT));
        parts.clear();
        assertThrows(IOException.class, () -> parts.accept(last(2), CLIENTBOUND, PayloadParts.TIMEOUT));
    }

    @Test void idleTimeoutReleasesOnlyStaleFragments() throws IOException {
        assertNull(parts.accept(first(1), CLIENTBOUND, 0));
        assertNull(parts.accept(first(2), CLIENTBOUND, 1));
        assertFalse(parts.expire(PayloadParts.TIMEOUT - 1));
        assertTrue(parts.expire(PayloadParts.TIMEOUT));
        assertFalse(parts.expire(PayloadParts.TIMEOUT));
        assertArrayEquals(data, parts.accept(last(2), CLIENTBOUND, PayloadParts.TIMEOUT));
        assertThrows(IOException.class, () -> parts.accept(last(1), CLIENTBOUND, PayloadParts.TIMEOUT));
    }

    @Test void laterFramesCannotHideAnExpiredMessage() throws IOException {
        assertNull(parts.accept(first(1), CLIENTBOUND, 0));
        var frame = new byte[]{PayloadWire.VERSION, PayloadWire.DATA};
        assertThrows(IOException.class, () -> parts.accept(frame, CLIENTBOUND, PayloadParts.TIMEOUT));
    }

    @Test void limits() throws IOException {
        for (int id = 1; id <= 4; id++) assertNull(parts.accept(first(id), CLIENTBOUND, 0));
        assertThrows(IOException.class, () -> parts.accept(first(5), CLIENTBOUND, 0));
        parts.clear();
        var large = new byte[PayloadParts.LIMIT];
        for (int id = 5; id <= 6; id++)
            assertNull(parts.accept(PayloadParts.slice(large, id, 0), CLIENTBOUND, 0));
        assertThrows(IOException.class, () -> parts.accept(first(7), CLIENTBOUND, 0));
        var tiny = new byte[]{PayloadWire.VERSION, PayloadWire.DATA};
        var receiver = new PayloadParts();
        for (int i = 0; i < 512; i++) receiver.accept(tiny, SERVERBOUND, 0);
        assertThrows(IOException.class, () -> receiver.accept(tiny, SERVERBOUND, 0));
        assertSame(tiny, receiver.accept(tiny, SERVERBOUND, 1_000_000_000L));
    }
}
