package net.minecraft.network.codec;

import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.tags.TagKey;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.Utf8String;
import net.minecraft.network.VarInt;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/** Minecraft wire primitives adapted to the R196 data streams. */
public final class ByteBufCodecs {
    private ByteBufCodecs() {}

    public static final int DEFAULT_MAX_COLLECTION = 65536;
    public static final int DEFAULT_MAX_BYTE_ARRAY = 1 << 20;

    public static final StreamCodec<StreamCodec.IO, Byte> BYTE =
            StreamCodec.ofIO((out, value) -> out.writeByte(value), DataInput::readByte);
    public static final StreamCodec<StreamCodec.IO, Short> SHORT =
            StreamCodec.ofIO((out, value) -> out.writeShort(value), DataInput::readShort);
    public static final StreamCodec<StreamCodec.IO, Integer> UNSIGNED_SHORT = StreamCodec.ofIO((out, value) -> {
        if (value < 0 || value > 65535) throw new IOException("Unsigned short out of range: " + value);
        out.writeShort(value);
    }, DataInput::readUnsignedShort);
    public static final StreamCodec<StreamCodec.IO, Integer> IO_VAR_INT =
            StreamCodec.ofIO(ByteBufCodecs::writeVarInt, ByteBufCodecs::readVarInt);
    public static final StreamCodec<StreamCodec.IO, OptionalInt> OPTIONAL_VAR_INT = StreamCodec.ofIO((out, value) -> {
        if (value.isEmpty()) {
            writeVarInt(out, 0);
        } else {
            int raw = value.getAsInt();
            if (raw < 0 || raw == Integer.MAX_VALUE) throw new IOException("Optional VarInt out of range: " + raw);
            writeVarInt(out, raw + 1);
        }
    }, in -> {
        int raw = readVarInt(in);
        if (raw < 0) throw new IOException("Negative optional VarInt: " + raw);
        return raw == 0 ? OptionalInt.empty() : OptionalInt.of(raw - 1);
    });
    public static final StreamCodec<StreamCodec.IO, Long> VAR_LONG =
            StreamCodec.ofIO(ByteBufCodecs::writeVarLong, ByteBufCodecs::readVarLong);
    public static final StreamCodec<StreamCodec.IO, Boolean> BOOL = StreamCodec.ofIO(DataOutput::writeBoolean, in -> {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IOException("Invalid boolean");
        return value == 1;
    });
    public static final StreamCodec<StreamCodec.IO, String> IO_STRING_UTF8 = ioStringUtf8(32767);

    public static final StreamCodec<StreamCodec.IO, Integer> INT = StreamCodec.ofIO(DataOutput::writeInt, DataInput::readInt);
    public static final StreamCodec<StreamCodec.IO, Long> LONG = StreamCodec.ofIO(DataOutput::writeLong, DataInput::readLong);
    public static final StreamCodec<StreamCodec.IO, Float> FLOAT = StreamCodec.ofIO(DataOutput::writeFloat, DataInput::readFloat);
    public static final StreamCodec<StreamCodec.IO, Double> DOUBLE = StreamCodec.ofIO(DataOutput::writeDouble, DataInput::readDouble);
    public static final StreamCodec<StreamCodec.IO, byte[]> BYTE_ARRAY = byteArray(DEFAULT_MAX_BYTE_ARRAY);

    public static StreamCodec<StreamCodec.IO, byte[]> byteArray(int maxSize) {
        if (maxSize < 0) throw new IllegalArgumentException("Negative byte array limit");
        return StreamCodec.ofIO((out, value) -> {
            if (value.length > maxSize) throw new IOException("Byte array too long: " + value.length + " > " + maxSize);
            writeVarInt(out, value.length);
            out.write(value);
        }, in -> {
            int length = readVarInt(in);
            if (length < 0 || length > maxSize) throw new IOException("Invalid byte array length: " + length);
            byte[] bytes = new byte[length];
            in.readFully(bytes);
            return bytes;
        });
    }

    public static <B extends StreamCodec.IO, V> StreamCodec.CodecOperation<B, V, Optional<V>> optional() {
        return ByteBufCodecs::optional;
    }

    public static <B extends StreamCodec.IO, T> StreamCodec<B, Optional<T>> optional(StreamCodec<B, T> codec) {
        return StreamCodec.ofChecked((buf, value) -> {
            BOOL.encode(buf, value.isPresent());
            if (value.isPresent()) codec.encode(buf, value.get());
        }, buf -> BOOL.decode(buf) ? Optional.of(codec.decode(buf)) : Optional.empty());
    }

    public static <B extends StreamCodec.IO, V> StreamCodec.CodecOperation<B, V, List<V>> list() {
        return list(DEFAULT_MAX_COLLECTION);
    }

    public static <B extends StreamCodec.IO, V> StreamCodec.CodecOperation<B, V, List<V>> list(int max) {
        if (max < 0) throw new IllegalArgumentException("Negative list limit");
        return codec -> list(codec, max);
    }

    public static <B extends StreamCodec.IO, T> StreamCodec<B, List<T>> list(StreamCodec<B, T> codec) {
        return list(codec, DEFAULT_MAX_COLLECTION);
    }

    public static <B extends StreamCodec.IO, T> StreamCodec<B, List<T>> list(StreamCodec<B, T> codec, int max) {
        if (max < 0) throw new IllegalArgumentException("Negative list limit");
        return StreamCodec.ofChecked((buf, values) -> {
            if (values.size() > max) throw new IOException("List too long");
            IO_VAR_INT.encode(buf, values.size());
            for (T value : values) codec.encode(buf, value);
        }, buf -> {
            int count = IO_VAR_INT.decode(buf);
            if (count < 0 || count > max) throw new IOException("Invalid list length");
            var values = new ArrayList<T>(Math.min(count, DEFAULT_MAX_COLLECTION));
            for (int i = 0; i < count; i++) values.add(codec.decode(buf));
            return List.copyOf(values);
        });
    }

    public static <B extends StreamCodec.IO, V, C extends Collection<V>> StreamCodec<B, C> ioCollection(
            IntFunction<C> factory, StreamCodec<? super B, V> codec) {
        return ioCollection(factory, codec, DEFAULT_MAX_COLLECTION);
    }

    public static <B extends StreamCodec.IO, V, C extends Collection<V>> StreamCodec<B, C> ioCollection(
            IntFunction<C> factory, StreamCodec<? super B, V> codec, int maxSize) {
        Objects.requireNonNull(factory);
        Objects.requireNonNull(codec);
        if (maxSize < 0) throw new IllegalArgumentException("Negative collection limit");
        return StreamCodec.ofChecked((buf, values) -> {
            if (values.size() > maxSize) throw new IOException("Collection too long: " + values.size() + " > " + maxSize);
            IO_VAR_INT.encode(buf, values.size());
            for (V value : values) codec.encode(buf, value);
        }, buf -> {
            int count = IO_VAR_INT.decode(buf);
            if (count < 0 || count > maxSize) throw new IOException("Invalid collection length: " + count);
            C values = factory.apply(Math.min(count, DEFAULT_MAX_COLLECTION));
            for (int i = 0; i < count; i++) values.add(codec.decode(buf));
            return values;
        });
    }

    public static <B extends StreamCodec.IO, K, V, M extends Map<K, V>> StreamCodec<B, M> ioMap(
            IntFunction<? extends M> factory, StreamCodec<? super B, K> keyCodec, StreamCodec<? super B, V> valueCodec) {
        return ioMap(factory, keyCodec, valueCodec, DEFAULT_MAX_COLLECTION);
    }

    public static <B extends StreamCodec.IO, K, V, M extends Map<K, V>> StreamCodec<B, M> ioMap(
            IntFunction<? extends M> factory, StreamCodec<? super B, K> keyCodec, StreamCodec<? super B, V> valueCodec,
            int maxSize) {
        Objects.requireNonNull(factory);
        Objects.requireNonNull(keyCodec);
        Objects.requireNonNull(valueCodec);
        if (maxSize < 0) throw new IllegalArgumentException("Negative map limit");
        return StreamCodec.ofChecked((buf, values) -> {
            if (values.size() > maxSize) throw new IOException("Map too large: " + values.size() + " > " + maxSize);
            IO_VAR_INT.encode(buf, values.size());
            for (Map.Entry<K, V> entry : values.entrySet()) {
                keyCodec.encode(buf, entry.getKey());
                valueCodec.encode(buf, entry.getValue());
            }
        }, buf -> {
            int count = IO_VAR_INT.decode(buf);
            if (count < 0 || count > maxSize) throw new IOException("Invalid map size: " + count);
            M values = factory.apply(Math.min(count, DEFAULT_MAX_COLLECTION));
            for (int i = 0; i < count; i++) {
                K key = keyCodec.decode(buf);
                V value = valueCodec.decode(buf);
                values.put(key, value);
            }
            return values;
        });
    }

    public static <B extends StreamCodec.IO, L, R> StreamCodec<B, Either<L, R>> either(
            StreamCodec<? super B, L> leftCodec, StreamCodec<? super B, R> rightCodec) {
        Objects.requireNonNull(leftCodec);
        Objects.requireNonNull(rightCodec);
        return StreamCodec.ofChecked((buf, value) -> {
            if (value.left().isPresent()) {
                BOOL.encode(buf, true);
                leftCodec.encode(buf, value.left().get());
            } else {
                BOOL.encode(buf, false);
                rightCodec.encode(buf, value.right().orElseThrow(() -> new IOException("Empty Either")));
            }
        }, buf -> BOOL.decode(buf) ? Either.left(leftCodec.decode(buf)) : Either.right(rightCodec.decode(buf)));
    }

    public static <B extends StreamCodec.IO, T> StreamCodec<B, T> idMapper(IntFunction<T> byId, ToIntFunction<T> toId) {
        Objects.requireNonNull(byId);
        Objects.requireNonNull(toId);
        return StreamCodec.ofChecked((buf, value) -> {
            int id = toId.applyAsInt(value);
            if (id < 0) throw new IOException("Negative id: " + id);
            IO_VAR_INT.encode(buf, id);
        }, buf -> {
            int id = IO_VAR_INT.decode(buf);
            T value = id >= 0 ? byId.apply(id) : null;
            if (value == null) throw new IOException("Unknown id: " + id);
            return value;
        });
    }

    public static <B extends StreamCodec.IO, T> StreamCodec<B, T> idMapper(IdMap<T> map) {
        Objects.requireNonNull(map);
        return idMapper(map::byId, map::getId);
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private final int max;
        BoundedOutput(int max) { this.max = max; }
        private void check(int add) {
            if (add > max - count) throw new IllegalArgumentException("Encoded value exceeds " + max + " bytes");
        }
        @Override public void write(int b) { check(1); super.write(b); }
        @Override public void write(byte[] b, int off, int len) { check(len); super.write(b, off, len); }
    }

    @SuppressWarnings("unchecked")
    private static <B extends StreamCodec.IO> B wrapOutput(B template, DataOutput out) {
        if (template instanceof RegistryFriendlyByteBuf r) {
            return (B) new RegistryFriendlyByteBuf(out, r.registryAccess(), r.getConnectionType());
        }
        if (template instanceof FriendlyByteBuf) return (B) new FriendlyByteBuf(out);
        return (B) StreamCodec.IO.writing(out);
    }

    @SuppressWarnings("unchecked")
    private static <B extends StreamCodec.IO> B wrapInput(B template, DataInput in) {
        if (template instanceof RegistryFriendlyByteBuf r) {
            return (B) new RegistryFriendlyByteBuf(in, r.registryAccess(), r.getConnectionType());
        }
        if (template instanceof FriendlyByteBuf) return (B) new FriendlyByteBuf(in);
        return (B) StreamCodec.IO.reading(in);
    }

    public static <B extends StreamCodec.IO, V> StreamCodec.CodecOperation<B, V, V> lengthPrefixed(int maxLength) {
        if (maxLength < 0) throw new IllegalArgumentException("Negative length limit");
        return codec -> lengthPrefixed(maxLength, codec);
    }

    public static <B extends StreamCodec.IO, V> StreamCodec<B, V> lengthPrefixed(int maxLength, StreamCodec<B, V> codec) {
        if (maxLength < 0) throw new IllegalArgumentException("Negative length limit");
        Objects.requireNonNull(codec);
        return StreamCodec.ofChecked((buf, value) -> {
            var bytes = new BoundedOutput(maxLength);
            try {
                codec.encode(wrapOutput(buf, new DataOutputStream(bytes)), value);
            } catch (IllegalArgumentException ex) {
                throw new IOException(ex.getMessage(), ex);
            }
            IO_VAR_INT.encode(buf, bytes.size());
            buf.output().write(bytes.toByteArray());
        }, buf -> {
            int length = IO_VAR_INT.decode(buf);
            if (length < 0 || length > maxLength) throw new IOException("Invalid length-prefixed size: " + length);
            byte[] bytes = new byte[length];
            buf.input().readFully(bytes);
            var stream = new ByteArrayInputStream(bytes);
            V result = codec.decode(wrapInput(buf, new DataInputStream(stream)));
            if (stream.available() != 0) throw new IOException("Trailing bytes in length-prefixed value");
            return result;
        });
    }

    /** A bounded JSON fallback for non-registry types without a dedicated binary representation. */
    public static <T> StreamCodec<StreamCodec.IO, T> fromCodec(Codec<T> codec) {
        var text = ioStringUtf8(1 << 20);
        return StreamCodec.ofChecked(
                (buf, value) -> text.encode(buf, codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IOException::new).toString()),
                buf -> codec.parse(JsonOps.INSTANCE, JsonParser.parseString(text.decode(buf))).getOrThrow(IOException::new));
    }

    public static <T> StreamCodec<RegistryFriendlyByteBuf, T> registry(ResourceKey<? extends Registry<T>> key) {
        Objects.requireNonNull(key);
        return StreamCodec.ofChecked((buf, value) -> {
            Registry<T> reg = buf.registryAccess().registryOrThrow(key);
            var name = reg.getResourceKey(value).orElseThrow(() -> new IOException("Unregistered value in " + key));
            buf.writeIdentifier(reg.resolve(name).identifier());
        }, buf -> {
            Registry<T> reg = buf.registryAccess().registryOrThrow(key);
            return reg.getOptional(buf.readIdentifier()).orElseThrow(() -> new IOException("Unknown value in " + key));
        });
    }

    public static <T> StreamCodec<RegistryFriendlyByteBuf, Holder<T>> holderRegistry(ResourceKey<? extends Registry<T>> key) {
        return StreamCodec.ofChecked((buf, holder) -> {
            var registry = buf.registryAccess().registryOrThrow(key);
            var name = holder.unwrapKey().orElseThrow(() -> new IOException("Missing holder key in " + key));
            if (registry.get(name).orElse(null) != holder.getDelegate()) throw new IOException("Foreign holder in " + key);
            buf.writeVarInt(registry.asHolderIdMap().getIdOrThrow(holder));
        },
                buf -> buf.registryAccess().registryOrThrow(key).asHolderIdMap().byIdOrThrow(buf.readVarInt()));
    }

    public static <T> StreamCodec<RegistryFriendlyByteBuf, Holder<T>> holder(
            ResourceKey<? extends Registry<T>> key, StreamCodec<? super RegistryFriendlyByteBuf, T> directCodec) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(directCodec);
        return StreamCodec.ofChecked((buf, holder) -> {
            Registry<T> reg = buf.registryAccess().registryOrThrow(key);
            if (holder.kind() == Holder.Kind.DIRECT) {
                BOOL.encode(buf, false);
                directCodec.encode(buf, holder.value());
            } else {
                var name = holder.unwrapKey().orElseThrow(() -> new IOException("Missing holder key in " + key));
                if (reg.get(name).orElse(null) != holder.getDelegate()) {
                    throw new IOException("Foreign holder in " + key);
                }
                BOOL.encode(buf, true);
                buf.writeIdentifier(reg.resolve(name).identifier());
            }
        }, buf -> {
            if (!BOOL.decode(buf)) {
                return Holder.direct(directCodec.decode(buf));
            }
            Registry<T> reg = buf.registryAccess().registryOrThrow(key);
            return reg.get(buf.readIdentifier()).orElseThrow(() -> new IOException("Unknown holder in " + key));
        });
    }

    /** A bounded fallback for registered types without a dedicated binary representation. */
    public static <T> StreamCodec<RegistryFriendlyByteBuf,T> fromCodecWithRegistries(com.mojang.serialization.Codec<T> codec) {
        var text = ioStringUtf8(1 << 20);
        return StreamCodec.ofChecked((buf, value) -> {
            var ops = net.minecraft.resources.RegistryOps.forLookup(buf.registryAccess());
            text.encode(buf, codec.encodeStart(ops, value).getOrThrow(IOException::new).toString());
        }, buf -> {
            var ops = net.minecraft.resources.RegistryOps.forLookup(buf.registryAccess());
            var json = com.google.gson.JsonParser.parseString(text.decode(buf));
            return codec.parse(ops, json).getOrThrow(IOException::new);
        });
    }

    /** Keep the set expression on the wire so a retained tag remains live after a reload. */
    public static <T> StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> holderSet(ResourceKey<? extends Registry<T>> registryKey) {
        return new StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>>() {
            private static final int NAMED_SET = -1;
            private final StreamCodec<RegistryFriendlyByteBuf, Holder<T>> holderCodec = ByteBufCodecs.holderRegistry(registryKey);
            private final Map<net.neoforged.neoforge.registries.holdersets.HolderSetType, StreamCodec<RegistryFriendlyByteBuf, ? extends net.neoforged.neoforge.registries.holdersets.ICustomHolderSet<T>>> holderSetCodecs = new java.util.concurrent.ConcurrentHashMap<>();

            private StreamCodec<RegistryFriendlyByteBuf, ? extends net.neoforged.neoforge.registries.holdersets.ICustomHolderSet<T>> holderSetCodec(net.neoforged.neoforge.registries.holdersets.HolderSetType type) {
                return this.holderSetCodecs.computeIfAbsent(type, key -> key.makeStreamCodec(registryKey));
            }

            private <H extends net.neoforged.neoforge.registries.holdersets.ICustomHolderSet<T>> H cast(net.neoforged.neoforge.registries.holdersets.ICustomHolderSet<T> holderSet) {
                return (H) holderSet;
            }

            public HolderSet<T> decode(RegistryFriendlyByteBuf input) {
                int count = input.readVarInt() - 1;
                // Neo: Co-opt negative VarInt values within the HolderSet codec as an HolderSetType id.
                // Vanilla uses 0 for tag and [1, Integer.MAX_VALUE] for list size [0, Integer.MAX_VALUE - 1].
                // So we may encode the registry id for custom holder set types in [Integer.MIN_VALUE + 1, -1] (local variable i must not be underflow).
                // The registry id for custom holder set types is (-1 - network id), while local variable i is (network id - 1), so the registry id would be (-2 - i).
                if (count < -1) {
                    return this.holderSetCodec(net.neoforged.neoforge.registries.NeoForgeRegistries.HOLDER_SET_TYPES.byIdOrThrow(-2 - count)).decode(input);
                }
                if (count == -1) {
                    HolderGetter<T> registry = input.registryAccess().lookupOrThrow(registryKey);
                    return registry.get(TagKey.create(registryKey, input.readIdentifier())).orElseThrow();
                }

                List<Holder<T>> holders = new ArrayList<>(Math.min(count, 65536));

                for (int i = 0; i < count; i++) {
                    holders.add(this.holderCodec.decode(input));
                }

                return HolderSet.direct(holders);
            }

            public void encode(RegistryFriendlyByteBuf output, HolderSet<T> value) {
                // Neo: Co-opt negative VarInt values within the HolderSet codec as an HolderSetType id.
                // Vanilla uses 0 for tag and [1, Integer.MAX_VALUE] for list size [0, Integer.MAX_VALUE - 1] (local variable i in decode() must not be underflow).
                // So we may encode the registry id for custom holder set types in [Integer.MIN_VALUE + 1, -1].
                // The network id for custom holder set types is (-1 - registry id)
                if (output.getConnectionType().isNeoForge() && value instanceof net.neoforged.neoforge.registries.holdersets.ICustomHolderSet<T> customHolderSet) {
                    output.writeVarInt(-1 - net.neoforged.neoforge.registries.NeoForgeRegistries.HOLDER_SET_TYPES.getId(customHolderSet.type()));
                    this.holderSetCodec(customHolderSet.type()).encode(output, cast(customHolderSet));
                    return;
                }
                Optional<TagKey<T>> key = value.unwrapKey();
                if (key.isPresent()) {
                    output.writeVarInt(0);
                    output.writeIdentifier(key.get().location());
                } else {
                    output.writeVarInt(value.size() + 1);

                    for (Holder<T> holder : value) {
                        this.holderCodec.encode(output, holder);
                    }
                }
            }
        };
    }

    public static void writeVarInt(DataOutput out, int value) throws IOException {
        while ((value & ~127) != 0) {
            out.writeByte((value & 127) | 128);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    public static int readVarInt(DataInput in) throws IOException {
        int value = 0;
        for (int shift = 0; shift <= 28; shift += 7) {
            int next = in.readUnsignedByte();
            if (shift == 28 && next > 15) throw new IOException("VarInt overflow");
            value |= (next & 127) << shift;
            if (next < 128) {
                if (shift != 0 && next == 0) throw new IOException("Overlong VarInt");
                return value;
            }
        }
        throw new IOException("Invalid VarInt");
    }

    public static void writeVarLong(DataOutput out, long value) throws IOException {
        while ((value & ~127L) != 0L) {
            out.writeByte((int) (value & 127L) | 128);
            value >>>= 7;
        }
        out.writeByte((int) value);
    }

    public static long readVarLong(DataInput in) throws IOException {
        long value = 0L;
        for (int shift = 0; shift <= 63; shift += 7) {
            int next = in.readUnsignedByte();
            if (shift == 63 && next > 1) throw new IOException("VarLong overflow");
            value |= (long) (next & 127) << shift;
            if (next < 128) {
                if (shift != 0 && next == 0) throw new IOException("Overlong VarLong");
                return value;
            }
        }
        throw new IOException("Invalid VarLong");
    }

    public static StreamCodec<StreamCodec.IO, String> ioStringUtf8(int maxChars) {
        if (maxChars < 0 || maxChars > Integer.MAX_VALUE / 3) throw new IllegalArgumentException("Invalid string limit");
        return StreamCodec.ofIO((out, value) -> {
            if (value.length() > maxChars) throw new IOException("String too long");
            ByteBuffer bytes = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(value));
            writeVarInt(out, bytes.remaining());
            out.write(bytes.array(), bytes.arrayOffset() + bytes.position(), bytes.remaining());
        }, in -> {
            int size = readVarInt(in);
            if (size < 0 || size > maxChars * 3) throw new IOException("Invalid UTF-8 length");
            byte[] bytes = new byte[size];
            in.readFully(bytes);
            String value = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (value.length() > maxChars) throw new IOException("String too long");
            return value;
        });
    }
    public static final StreamCodec<ByteBuf, Integer> VAR_INT = StreamCodec.of(VarInt::write, VarInt::read);
    public static final StreamCodec<ByteBuf, String> STRING_UTF8 = stringUtf8(32767);

    public static StreamCodec<ByteBuf, String> stringUtf8(int maxStringLength) {
        return new StreamCodec<ByteBuf, String>() {
            public String decode(ByteBuf input) {
                return Utf8String.read(input, maxStringLength);
            }

            public void encode(ByteBuf output, String value) {
                Utf8String.write(output, value, maxStringLength);
            }
        };
    }

    public static int readCount(ByteBuf input, int maxSize) {
        int count = VarInt.read(input);
        if (count > maxSize) {
            throw new DecoderException(count + " elements exceeded max size of: " + maxSize);
        } else {
            return count;
        }
    }

    public static void writeCount(ByteBuf output, int count, int maxSize) {
        if (count > maxSize) {
            throw new EncoderException(count + " elements exceeded max size of: " + maxSize);
        }

        VarInt.write(output, count);
    }

    public static <B extends ByteBuf, V, C extends Collection<V>> StreamCodec<B, C> collection(IntFunction<C> constructor, StreamCodec<? super B, V> elementCodec) {
        return collection(constructor, elementCodec, Integer.MAX_VALUE);
    }

    public static <B extends ByteBuf, V, C extends Collection<V>> StreamCodec<B, C> collection(
        IntFunction<C> constructor, StreamCodec<? super B, V> elementCodec, int maxSize
    ) {
        return new StreamCodec<B, C>() {
            public C decode(B input) {
                int count = ByteBufCodecs.readCount(input, maxSize);
                C result = constructor.apply(Math.min(count, 65536));

                for (int i = 0; i < count; i++) {
                    result.add(elementCodec.decode(input));
                }

                return result;
            }

            public void encode(B output, C value) {
                ByteBufCodecs.writeCount(output, value.size(), maxSize);

                for (V element : value) {
                    elementCodec.encode(output, element);
                }
            }
        };
    }

    public static <B extends ByteBuf, K, V, M extends Map<K, V>> StreamCodec<B, M> map(
        IntFunction<? extends M> constructor, StreamCodec<? super B, K> keyCodec, StreamCodec<? super B, V> valueCodec
    ) {
        return map(constructor, keyCodec, valueCodec, Integer.MAX_VALUE);
    }

    public static <B extends ByteBuf, K, V, M extends Map<K, V>> StreamCodec<B, M> map(
        IntFunction<? extends M> constructor, StreamCodec<? super B, K> keyCodec, StreamCodec<? super B, V> valueCodec, int maxSize
    ) {
        return new StreamCodec<B, M>() {
            public void encode(B output, M map) {
                ByteBufCodecs.writeCount(output, map.size(), maxSize);
                for (var entry : map.entrySet()) {
                    keyCodec.encode(output, entry.getKey());
                    valueCodec.encode(output, entry.getValue());
                }
            }

            public M decode(B input) {
                int count = ByteBufCodecs.readCount(input, maxSize);
                M result = (M)constructor.apply(Math.min(count, 65536));

                for (int i = 0; i < count; i++) {
                    K key = keyCodec.decode(input);
                    V value = valueCodec.decode(input);
                    result.put(key, value);
                }

                return result;
            }
        };
    }

}
