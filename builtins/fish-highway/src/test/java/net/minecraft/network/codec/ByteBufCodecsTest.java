package net.minecraft.network.codec;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class ByteBufCodecsTest {
    private static StreamCodec.IO input(int... bytes) {
        var buffer = new ByteArrayOutputStream();
        for (int value : bytes) buffer.write(value);
        return StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(buffer.toByteArray())));
    }

    private static <T> T roundTrip(StreamCodec<StreamCodec.IO, T> codec, T value) throws IOException {
        var bytes = new ByteArrayOutputStream();
        codec.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)), value);
        var stream = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        T result = codec.decode(StreamCodec.IO.reading(stream));
        assertEquals(-1, stream.read());
        return result;
    }

    @Test
    void signedVarInts() throws IOException {
        for (int value : new int[]{0, 127, 128, 16383, 16384, Integer.MAX_VALUE, -1, Integer.MIN_VALUE}) {
            assertEquals(value, roundTrip(ByteBufCodecs.VAR_INT, value));
        }
        assertEquals(300, ByteBufCodecs.VAR_INT.decode(input(0xac, 2)));
        assertThrows(IOException.class, () -> ByteBufCodecs.VAR_INT.decode(input(128)));
        assertThrows(IOException.class, () -> ByteBufCodecs.VAR_INT.decode(input(128, 0)));
        assertThrows(IOException.class, () -> ByteBufCodecs.VAR_INT.decode(input(255, 255, 255, 255, 16)));
    }

    @Test
    void strictBooleans() throws IOException {
        assertTrue(roundTrip(ByteBufCodecs.BOOL, true));
        assertFalse(roundTrip(ByteBufCodecs.BOOL, false));
        assertThrows(IOException.class, () -> ByteBufCodecs.BOOL.decode(input(2)));
    }

    @Test
    void boundedUtf8() throws IOException {
        var codec = ByteBufCodecs.stringUtf8(2);
        assertEquals("铜剑", roundTrip(codec, "铜剑"));
        assertEquals("", roundTrip(codec, ""));
        assertThrows(IOException.class, () -> roundTrip(codec, "abc"));
        assertThrows(IOException.class, () -> codec.decode(input(7)));
        assertThrows(IOException.class, () -> codec.decode(input(3, 65, 66, 67)));
        assertThrows(IOException.class, () -> codec.decode(input(1, 255)));
        assertThrows(IOException.class, () -> codec.decode(input(2, 65)));
    }
}
