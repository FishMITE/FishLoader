package net.minecraft.network;

import com.mojang.datafixers.util.Either;
import java.io.*;
import java.time.Instant;
import java.util.*;
import java.util.function.IntFunction;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** A single reading or writing view over a bounded packet stream. */
public class FriendlyByteBuf extends StreamCodec.IO {
    public FriendlyByteBuf(DataInput input) { super(input, null); }
    public FriendlyByteBuf(DataOutput output) { super(null, output); }

    private DataInput requireInput() throws IOException {
        DataInput in = input();
        if (in == null) throw new IOException("Write-only packet stream");
        return in;
    }

    private DataOutput requireOutput() throws IOException {
        DataOutput out = output();
        if (out == null) throw new IOException("Read-only packet stream");
        return out;
    }

    public boolean readBoolean() throws IOException { return ByteBufCodecs.BOOL.decode(this); }
    public void writeBoolean(boolean value) throws IOException { ByteBufCodecs.BOOL.encode(this, value); }

    public byte readByte() throws IOException { return requireInput().readByte(); }
    public int readUnsignedByte() throws IOException { return requireInput().readUnsignedByte(); }
    public void writeByte(int value) throws IOException { requireOutput().writeByte(value); }

    public short readShort() throws IOException { return requireInput().readShort(); }
    public int readUnsignedShort() throws IOException { return requireInput().readUnsignedShort(); }
    public void writeShort(int value) throws IOException { requireOutput().writeShort(value); }

    public int readInt() throws IOException { return requireInput().readInt(); }
    public void writeInt(int value) throws IOException { requireOutput().writeInt(value); }

    public long readLong() throws IOException { return requireInput().readLong(); }
    public void writeLong(long value) throws IOException { requireOutput().writeLong(value); }

    public float readFloat() throws IOException { return requireInput().readFloat(); }
    public void writeFloat(float value) throws IOException { requireOutput().writeFloat(value); }

    public double readDouble() throws IOException { return requireInput().readDouble(); }
    public void writeDouble(double value) throws IOException { requireOutput().writeDouble(value); }

    public int readVarInt() throws IOException { return ByteBufCodecs.VAR_INT.decode(this); }
    public void writeVarInt(int value) throws IOException { ByteBufCodecs.VAR_INT.encode(this, value); }

    public long readVarLong() throws IOException { return ByteBufCodecs.VAR_LONG.decode(this); }
    public void writeVarLong(long value) throws IOException { ByteBufCodecs.VAR_LONG.encode(this, value); }

    public String readUtf() throws IOException { return ByteBufCodecs.STRING_UTF8.decode(this); }
    public void writeUtf(String value) throws IOException { ByteBufCodecs.STRING_UTF8.encode(this, value); }

    public String readUtf(int maxLength) throws IOException { return ByteBufCodecs.stringUtf8(maxLength).decode(this); }
    public void writeUtf(String value, int maxLength) throws IOException { ByteBufCodecs.stringUtf8(maxLength).encode(this, value); }

    public Identifier readIdentifier() throws IOException { return Identifier.STREAM_CODEC.decode(this); }
    public void writeIdentifier(Identifier value) throws IOException { Identifier.STREAM_CODEC.encode(this, value); }

    public byte[] readByteArray() throws IOException { return readByteArray(ByteBufCodecs.DEFAULT_MAX_BYTE_ARRAY); }
    public byte[] readByteArray(int maxSize) throws IOException { return ByteBufCodecs.byteArray(maxSize).decode(this); }
    public void writeByteArray(byte[] bytes) throws IOException {
        writeVarInt(bytes.length);
        requireOutput().write(bytes);
    }

    public int[] readVarIntArray() throws IOException { return readVarIntArray(ByteBufCodecs.DEFAULT_MAX_COLLECTION); }
    public int[] readVarIntArray(int maxSize) throws IOException {
        if (maxSize < 0) throw new IllegalArgumentException("Negative array limit");
        int count = readVarInt();
        if (count < 0 || count > maxSize) throw new IOException("Invalid VarInt array length: " + count);
        int[] values = new int[count];
        for (int i = 0; i < count; i++) values[i] = readVarInt();
        return values;
    }
    public void writeVarIntArray(int[] values) throws IOException {
        writeVarInt(values.length);
        for (int value : values) writeVarInt(value);
    }

    public long[] readLongArray() throws IOException { return readLongArray(ByteBufCodecs.DEFAULT_MAX_COLLECTION); }
    public long[] readLongArray(int maxSize) throws IOException {
        if (maxSize < 0) throw new IllegalArgumentException("Negative array limit");
        int count = readVarInt();
        if (count < 0 || count > maxSize) throw new IOException("Invalid long array length: " + count);
        long[] values = new long[count];
        for (int i = 0; i < count; i++) values[i] = readLong();
        return values;
    }
    public void writeLongArray(long[] values) throws IOException {
        writeVarInt(values.length);
        for (long value : values) writeLong(value);
    }

    public BitSet readBitSet() throws IOException { return BitSet.valueOf(readLongArray()); }
    public void writeBitSet(BitSet bitSet) throws IOException { writeLongArray(bitSet.toLongArray()); }

    public UUID readUUID() throws IOException { return UUIDUtil.STREAM_CODEC.decode(this); }
    public void writeUUID(UUID value) throws IOException { UUIDUtil.STREAM_CODEC.encode(this, value); }

    public Instant readInstant() throws IOException { return Instant.ofEpochMilli(readLong()); }
    public void writeInstant(Instant value) throws IOException { writeLong(value.toEpochMilli()); }

    public <T extends Enum<T>> T readEnum(Class<T> enumClass) throws IOException {
        T[] constants = enumClass.getEnumConstants();
        if (constants == null) throw new IllegalArgumentException("Not an enum class: " + enumClass.getName());
        int ordinal = readVarInt();
        if (ordinal < 0 || ordinal >= constants.length) {
            throw new IOException("Invalid enum ordinal " + ordinal + " for " + enumClass.getName());
        }
        return constants[ordinal];
    }
    public void writeEnum(Enum<?> value) throws IOException { writeVarInt(value.ordinal()); }

    public <T> ResourceKey<T> readResourceKey(ResourceKey<? extends Registry<T>> registryKey) throws IOException {
        return ResourceKey.create(registryKey, readIdentifier());
    }
    public void writeResourceKey(ResourceKey<?> key) throws IOException { writeIdentifier(key.identifier()); }

    public <T> Optional<T> readOptional(StreamCodec.Decoder<? super FriendlyByteBuf, T> reader) throws IOException {
        return readBoolean() ? Optional.of(reader.decode(this)) : Optional.empty();
    }
    public <T> void writeOptional(Optional<T> value, StreamCodec.Encoder<? super FriendlyByteBuf, T> writer) throws IOException {
        writeBoolean(value.isPresent());
        if (value.isPresent()) writer.encode(this, value.get());
    }

    public <T> T readNullable(StreamCodec.Decoder<? super FriendlyByteBuf, T> reader) throws IOException {
        return readBoolean() ? reader.decode(this) : null;
    }
    public <T> void writeNullable(T value, StreamCodec.Encoder<? super FriendlyByteBuf, T> writer) throws IOException {
        writeBoolean(value != null);
        if (value != null) writer.encode(this, value);
    }

    public <T, C extends Collection<T>> C readCollection(
            IntFunction<C> factory, StreamCodec.Decoder<? super FriendlyByteBuf, T> reader) throws IOException {
        int count = readVarInt();
        if (count < 0 || count > ByteBufCodecs.DEFAULT_MAX_COLLECTION) {
            throw new IOException("Invalid collection length: " + count);
        }
        C result = factory.apply(count);
        for (int i = 0; i < count; i++) result.add(reader.decode(this));
        return result;
    }
    public <T> void writeCollection(
            Collection<T> values, StreamCodec.Encoder<? super FriendlyByteBuf, T> writer) throws IOException {
        if (values.size() > ByteBufCodecs.DEFAULT_MAX_COLLECTION) {
            throw new IOException("Collection too long: " + values.size());
        }
        writeVarInt(values.size());
        for (T value : values) writer.encode(this, value);
    }

    public <T> List<T> readList(StreamCodec.Decoder<? super FriendlyByteBuf, T> reader) throws IOException {
        return readCollection(ArrayList::new, reader);
    }

    public <K, V, M extends Map<K, V>> M readMap(
            IntFunction<M> factory,
            StreamCodec.Decoder<? super FriendlyByteBuf, K> keyReader,
            StreamCodec.Decoder<? super FriendlyByteBuf, V> valueReader) throws IOException {
        int count = readVarInt();
        if (count < 0 || count > ByteBufCodecs.DEFAULT_MAX_COLLECTION) {
            throw new IOException("Invalid map size: " + count);
        }
        M result = factory.apply(count);
        for (int i = 0; i < count; i++) {
            K key = keyReader.decode(this);
            V value = valueReader.decode(this);
            result.put(key, value);
        }
        return result;
    }
    public <K, V> void writeMap(
            Map<K, V> map,
            StreamCodec.Encoder<? super FriendlyByteBuf, K> keyWriter,
            StreamCodec.Encoder<? super FriendlyByteBuf, V> valueWriter) throws IOException {
        if (map.size() > ByteBufCodecs.DEFAULT_MAX_COLLECTION) {
            throw new IOException("Map too large: " + map.size());
        }
        writeVarInt(map.size());
        for (Map.Entry<K, V> entry : map.entrySet()) {
            keyWriter.encode(this, entry.getKey());
            valueWriter.encode(this, entry.getValue());
        }
    }

    public <L, R> Either<L, R> readEither(
            StreamCodec.Decoder<? super FriendlyByteBuf, L> left,
            StreamCodec.Decoder<? super FriendlyByteBuf, R> right) throws IOException {
        return readBoolean() ? Either.left(left.decode(this)) : Either.right(right.decode(this));
    }
    public <L, R> void writeEither(
            Either<L, R> value,
            StreamCodec.Encoder<? super FriendlyByteBuf, L> left,
            StreamCodec.Encoder<? super FriendlyByteBuf, R> right) throws IOException {
        if (value.left().isPresent()) {
            writeBoolean(true);
            left.encode(this, value.left().get());
        } else {
            writeBoolean(false);
            right.encode(this, value.right().orElseThrow(() -> new IOException("Empty Either")));
        }
    }
}
