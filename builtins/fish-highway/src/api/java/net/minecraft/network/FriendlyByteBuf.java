package net.minecraft.network;

import java.io.*;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** A single reading or writing view over a bounded packet stream. */
public class FriendlyByteBuf extends StreamCodec.IO {
    public FriendlyByteBuf(DataInput input) { super(input, null); }
    public FriendlyByteBuf(DataOutput output) { super(null, output); }

    public int readVarInt() { return ByteBufCodecs.IO_VAR_INT.decode(this); }
    public void writeVarInt(int value) { ByteBufCodecs.IO_VAR_INT.encode(this, value); }
    public String readUtf() { return ByteBufCodecs.IO_STRING_UTF8.decode(this); }
    public void writeUtf(String value) { ByteBufCodecs.IO_STRING_UTF8.encode(this, value); }
    public Identifier readIdentifier() { return Identifier.IO_CODEC.decode(this); }
    public void writeIdentifier(Identifier value) { Identifier.IO_CODEC.encode(this, value); }
}
