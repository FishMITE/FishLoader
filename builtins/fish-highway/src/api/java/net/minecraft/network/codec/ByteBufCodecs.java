package net.minecraft.network.codec;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.Utf8String;
import net.minecraft.network.VarInt;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.tags.TagKey;
import net.minecraft.core.HolderGetter;
import java.util.function.IntFunction;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;

/** Minecraft wire primitives adapted to the R196 data streams. */
public final class ByteBufCodecs {
    private ByteBufCodecs() {}

    public static final StreamCodec<StreamCodec.IO, Integer> IO_VAR_INT =
            StreamCodec.ofIO(ByteBufCodecs::writeVarInt, ByteBufCodecs::readVarInt);
    public static final StreamCodec<StreamCodec.IO, Float> IO_FLOAT = StreamCodec.ofIO(DataOutput::writeFloat, DataInput::readFloat);
    public static final StreamCodec<StreamCodec.IO, Boolean> BOOL = StreamCodec.ofIO(DataOutput::writeBoolean, in -> {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IOException("Invalid boolean");
        return value == 1;
    });
    public static final StreamCodec<StreamCodec.IO, String> IO_STRING_UTF8 = ioStringUtf8(32767);

    public static final StreamCodec<StreamCodec.IO, Integer> INT = StreamCodec.ofIO(DataOutput::writeInt, DataInput::readInt);
    public static final StreamCodec<StreamCodec.IO, Long> LONG = StreamCodec.ofIO(DataOutput::writeLong, DataInput::readLong);

    public static <B extends StreamCodec.IO, T> StreamCodec<B, java.util.Optional<T>> optional(StreamCodec<B, T> codec) {
        return StreamCodec.ofChecked((buf, value) -> {
            BOOL.encode(buf, value.isPresent());
            if (value.isPresent()) codec.encode(buf, value.get());
        }, buf -> BOOL.decode(buf) ? java.util.Optional.of(codec.decode(buf)) : java.util.Optional.empty());
    }

    public static <B extends StreamCodec.IO, T> StreamCodec<B, java.util.List<T>> list(StreamCodec<B, T> codec, int max) {
        if (max < 0) throw new IllegalArgumentException("Negative list limit");
        return StreamCodec.ofChecked((buf, values) -> {
            if (values.size() > max) throw new IOException("List too long");
            IO_VAR_INT.encode(buf, values.size());
            for (T value : values) codec.encode(buf, value);
        }, buf -> {
            int count = IO_VAR_INT.decode(buf);
            if (count < 0 || count > max) throw new IOException("Invalid list length");
            var values = new java.util.ArrayList<T>();
            for (int i = 0; i < count; i++) values.add(codec.decode(buf));
            return java.util.List.copyOf(values);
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

    public static <T> StreamCodec<RegistryFriendlyByteBuf, Holder<T>> holderRegistry(ResourceKey<? extends Registry<T>> key) {
        return StreamCodec.of((buf, holder) -> buf.writeVarInt(buf.registryAccess().registryOrThrow(key).asHolderIdMap().getIdOrThrow(holder)),
                buf -> buf.registryAccess().registryOrThrow(key).asHolderIdMap().byIdOrThrow(buf.readVarInt()));
    }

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
                if (output.supportsCustomHolderSets() && value instanceof net.neoforged.neoforge.registries.holdersets.ICustomHolderSet<T> customHolderSet) {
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
