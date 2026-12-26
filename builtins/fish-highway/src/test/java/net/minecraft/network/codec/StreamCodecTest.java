package net.minecraft.network.codec;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class StreamCodecTest {
    private static final StreamCodec<StreamCodec.IO, Integer> INT =
            StreamCodec.ofIO(DataOutput::writeInt, DataInput::readInt);

    @Test
    void readsAndWritesLegacyBytes() throws IOException {
        var codec = INT.map(Integer::toHexString, value -> Integer.parseInt(value, 16));
        byte[] legacy = {0x46, 0x48, 0x57, 9};
        var input = StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(legacy)));
        assertEquals("46485709", codec.decode(input));
        assertThrows(EOFException.class, () -> codec.decode(input));
        var bytes = new ByteArrayOutputStream();
        var output = StreamCodec.IO.writing(new DataOutputStream(bytes));
        codec.encode(output, "46485709");
        assertArrayEquals(legacy, bytes.toByteArray());
        assertThrows(IOException.class, () -> INT.decode(output));
        assertThrows(IOException.class, () -> INT.encode(input, 0));
    }
}
