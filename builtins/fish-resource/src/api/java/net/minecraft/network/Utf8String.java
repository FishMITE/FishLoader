package net.minecraft.network;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.codec.StreamCodec;

public class Utf8String {
    public static final StreamCodec<StreamCodec.IO, String> STRING_UTF8 = codec(32767);

    public static StreamCodec<StreamCodec.IO, String> codec(int maxChars) {
        if (maxChars < 0 || maxChars > Integer.MAX_VALUE / 3) throw new IllegalArgumentException("Invalid string limit");
        return StreamCodec.ofIO((out, value) -> write(out, value, maxChars), in -> read(in, maxChars));
    }

    public static void write(DataOutput out, CharSequence value, int maxChars) throws IOException {
        if (value.length() > maxChars) throw new IOException("String too long");
        ByteBuffer bytes = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(value));
        VarInt.write(out, bytes.remaining());
        out.write(bytes.array(), bytes.arrayOffset() + bytes.position(), bytes.remaining());
    }

    public static String read(DataInput in, int maxChars) throws IOException {
        if (maxChars < 0 || maxChars > Integer.MAX_VALUE / 3) throw new IllegalArgumentException("Invalid string limit");
        int size = VarInt.read(in);
        if (size < 0 || size > maxChars * 3) throw new IOException("Invalid UTF-8 length");
        byte[] bytes = new byte[size];
        in.readFully(bytes);
        String value = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        if (value.length() > maxChars) throw new IOException("String too long");
        return value;
    }
}
