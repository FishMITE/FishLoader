package net.minecraft.network;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

public class VarInt {
    public static final int MAX_VARINT_SIZE = 5;
    private static final int DATA_BITS_MASK = 127;
    private static final int CONTINUATION_BIT_MASK = 128;
    private static final int DATA_BITS_PER_BYTE = 7;

    public static int getByteSize(int value) {
        for (int i = 1; i < 5; i++) {
            if ((value & -1 << i * 7) == 0) {
                return i;
            }
        }

        return 5;
    }

    public static boolean hasContinuationBit(byte in) {
        return (in & 128) == 128;
    }

    public static DataOutput write(DataOutput out, int value) throws IOException {
        while ((value & ~127) != 0) {
            out.writeByte((value & 127) | 128);
            value >>>= 7;
        }
        out.writeByte(value);
        return out;
    }

    public static int read(DataInput in) throws IOException {
        int value = 0;
        for (int shift = 0; shift <= 28; shift += 7) {
            int next = in.readUnsignedByte();
            if (shift == 28 && next > 15) throw new IOException("VarInt overflow");
            value |= (next & 127) << shift;
            if (!hasContinuationBit((byte) next)) {
                if (shift != 0 && next == 0) throw new IOException("Overlong VarInt");
                return value;
            }
        }
        throw new IOException("Invalid VarInt");
    }
}
