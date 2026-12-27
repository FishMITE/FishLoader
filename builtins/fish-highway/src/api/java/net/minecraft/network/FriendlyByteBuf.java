package net.minecraft.network;

import java.io.*;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** A single reading or writing view over a bounded packet stream. */
public class FriendlyByteBuf extends StreamCodec.IO {
    public FriendlyByteBuf(DataInput input) { super(input, null); }
    public FriendlyByteBuf(DataOutput output) { super(null, output); }

    public int readVarInt() throws IOException { return ByteBufCodecs.VAR_INT.decode(this); }
    public void writeVarInt(int value) throws IOException { ByteBufCodecs.VAR_INT.encode(this, value); }
    public String readUtf() throws IOException { return ByteBufCodecs.STRING_UTF8.decode(this); }
    public void writeUtf(String value) throws IOException { ByteBufCodecs.STRING_UTF8.encode(this, value); }
    public Identifier readIdentifier() throws IOException { return Identifier.STREAM_CODEC.decode(this); }
    public void writeIdentifier(Identifier value) throws IOException { Identifier.STREAM_CODEC.encode(this, value); }
}
