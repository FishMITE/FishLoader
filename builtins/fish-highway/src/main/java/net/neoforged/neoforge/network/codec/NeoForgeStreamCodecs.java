package net.neoforged.neoforge.network.codec;

import com.mojang.datafixers.util.Either;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.ChunkCoordIntPair;
import net.minecraft.CompressedStreamTools;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.Packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** NeoForge 26.4-aligned StreamCodec helpers adapted to FishHighway's StreamCodec.IO streams. */
public final class NeoForgeStreamCodecs {
    public static final StreamCodec<StreamCodec.IO, Unit> UNIT = Unit.STREAM_CODEC;

    public static final StreamCodec<StreamCodec.IO, ChunkCoordIntPair> CHUNK_POS = ByteBufCodecs.LONG.map(
            packed -> new ChunkCoordIntPair((int) packed.longValue(), (int) (packed >>> 32)),
            pos -> ((long) pos.chunkXPos & 0xFFFFFFFFL) | (((long) pos.chunkZPos & 0xFFFFFFFFL) << 32));

    public static final StreamCodec<StreamCodec.IO, NBTTagCompound> COMPOUND_TAG = compoundTag(1 << 20);
    public static final StreamCodec<StreamCodec.IO, Optional<NBTTagCompound>> OPTIONAL_COMPOUND_TAG =
            ByteBufCodecs.optional(COMPOUND_TAG);

    public static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> OPTIONAL_ITEM_STACK = StreamCodec.of(
            (buf, value) -> Packet.writeItemStack(value, buf.output()),
            buf -> Packet.readItemStack(buf.input()));

    public static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> ITEM_STACK = StreamCodec.of((buf, value) -> {
        if (value == null || value.stackSize <= 0) throw new IOException("Empty ItemStack");
        OPTIONAL_ITEM_STACK.encode(buf, value);
    }, buf -> {
        ItemStack value = OPTIONAL_ITEM_STACK.decode(buf);
        if (value == null || value.stackSize <= 0) throw new IOException("Empty ItemStack");
        return value;
    });

    private NeoForgeStreamCodecs() {}

    private static final class Overflow extends RuntimeException {
        Overflow(String message) { super(message); }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private final int max;
        BoundedOutput(int max) { this.max = max; }
        private void check(int add) {
            if (add > max - count) throw new Overflow("Compound tag exceeds " + max + " bytes");
        }
        @Override public void write(int b) { check(1); super.write(b); }
        @Override public void write(byte[] b, int off, int len) { check(len); super.write(b, off, len); }
    }

    public static StreamCodec<StreamCodec.IO, NBTTagCompound> compoundTag(int maxBytes) {
        if (maxBytes < 0) throw new IllegalArgumentException("Negative compound tag limit");
        return StreamCodec.ofIO((out, tag) -> {
            Objects.requireNonNull(tag, "NBTTagCompound");
            var buffer = new BoundedOutput(maxBytes);
            try {
                CompressedStreamTools.write(tag, new DataOutputStream(buffer));
            } catch (Overflow ex) {
                throw new IOException(ex.getMessage(), ex);
            }
            ByteBufCodecs.writeVarInt(out, buffer.size());
            out.write(buffer.toByteArray());
        }, in -> {
            int length = ByteBufCodecs.readVarInt(in);
            if (length < 0 || length > maxBytes) throw new IOException("Invalid compound tag length: " + length);
            byte[] bytes = new byte[length];
            in.readFully(bytes);
            var stream = new ByteArrayInputStream(bytes);
            NBTTagCompound tag = CompressedStreamTools.read(new DataInputStream(stream));
            if (stream.available() != 0) throw new IOException("Trailing bytes in compound tag");
            return tag;
        });
    }

    public static <V extends Enum<V>> StreamCodec<StreamCodec.IO, V> enumCodec(Class<V> enumClass) {
        V[] constants = enumClass.getEnumConstants();
        if (constants == null) throw new IllegalArgumentException("Not an enum class: " + enumClass.getName());
        return StreamCodec.ofIO((out, value) -> ByteBufCodecs.writeVarInt(out, value.ordinal()), in -> {
            int ordinal = ByteBufCodecs.readVarInt(in);
            if (ordinal < 0 || ordinal >= constants.length) {
                throw new IOException("Invalid enum ordinal " + ordinal + " for " + enumClass.getName());
            }
            return constants[ordinal];
        });
    }

    public static <B, V> StreamCodec<B, V> lazy(Supplier<StreamCodec<B, V>> supplier) {
        Objects.requireNonNull(supplier);
        return new StreamCodec<>() {
            private volatile StreamCodec<B, V> delegate;

            private StreamCodec<B, V> get() {
                StreamCodec<B, V> current = delegate;
                if (current == null) {
                    synchronized (this) {
                        current = delegate;
                        if (current == null) {
                            current = Objects.requireNonNull(supplier.get());
                            delegate = current;
                        }
                    }
                }
                return current;
            }

            @Override
            public V decode(B buffer) throws IOException {
                return get().decode(buffer);
            }

            @Override
            public void encode(B buffer, V value) throws IOException {
                get().encode(buffer, value);
            }
        };
    }

    public static <B, V> StreamCodec<B, V> uncheckedUnit(V expectedValue) {
        return StreamCodec.of((buf, value) -> {}, buf -> expectedValue);
    }

    public static <B extends StreamCodec.IO, L, R> StreamCodec<B, Either<L, R>> either(
            StreamCodec<? super B, L> left, StreamCodec<? super B, R> right) {
        return ByteBufCodecs.either(left, right);
    }

    public static <V> StreamCodec<RegistryFriendlyByteBuf, V> connectionAware(
            StreamCodec<? super RegistryFriendlyByteBuf, V> neoForgeCodec,
            StreamCodec<? super RegistryFriendlyByteBuf, V> vanillaCodec) {
        Objects.requireNonNull(neoForgeCodec);
        Objects.requireNonNull(vanillaCodec);
        return StreamCodec.of(
                (buf, value) -> {
                    if (buf.getConnectionType().isNeoForge()) neoForgeCodec.encode(buf, value);
                    else vanillaCodec.encode(buf, value);
                },
                buf -> buf.getConnectionType().isNeoForge() ? neoForgeCodec.decode(buf) : vanillaCodec.decode(buf));
    }

    public static <V> StreamCodec<RegistryFriendlyByteBuf, V> connectionAware(
            Function<ConnectionType, ? extends StreamCodec<? super RegistryFriendlyByteBuf, V>> codecFactory) {
        Objects.requireNonNull(codecFactory);
        return StreamCodec.of((buf, value) -> {
            ConnectionType type = buf.getConnectionType();
            StreamCodec<? super RegistryFriendlyByteBuf, V> codec = codecFactory.apply(type);
            if (codec == null) throw new IOException("No codec for connection type " + type);
            codec.encode(buf, value);
        }, buf -> {
            ConnectionType type = buf.getConnectionType();
            StreamCodec<? super RegistryFriendlyByteBuf, V> codec = codecFactory.apply(type);
            if (codec == null) throw new IOException("No codec for connection type " + type);
            return codec.decode(buf);
        });
    }

    public static <B, V, T1, T2, T3, T4, T5, T6, T7> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec.Constructor7<T1, T2, T3, T4, T5, T6, T7, V> make) {
        return StreamCodec.composite(c1, get1, c2, get2, c3, get3, c4, get4, c5, get5, c6, get6, c7, get7, make);
    }

    public static <B, V, T1, T2, T3, T4, T5, T6, T7, T8> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec.Constructor8<T1, T2, T3, T4, T5, T6, T7, T8, V> make) {
        return StreamCodec.composite(c1, get1, c2, get2, c3, get3, c4, get4, c5, get5, c6, get6, c7, get7, c8, get8, make);
    }

    public static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            StreamCodec.Constructor9<T1, T2, T3, T4, T5, T6, T7, T8, T9, V> make) {
        return StreamCodec.composite(c1, get1, c2, get2, c3, get3, c4, get4, c5, get5, c6, get6, c7, get7, c8, get8,
                c9, get9, make);
    }

    public static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            StreamCodec<? super B, T10> c10, Function<V, T10> get10,
            StreamCodec.Constructor10<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, V> make) {
        return StreamCodec.composite(c1, get1, c2, get2, c3, get3, c4, get4, c5, get5, c6, get6, c7, get7, c8, get8,
                c9, get9, c10, get10, make);
    }

    public static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            StreamCodec<? super B, T10> c10, Function<V, T10> get10,
            StreamCodec<? super B, T11> c11, Function<V, T11> get11,
            StreamCodec.Constructor11<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, V> make) {
        return StreamCodec.composite(c1, get1, c2, get2, c3, get3, c4, get4, c5, get5, c6, get6, c7, get7, c8, get8,
                c9, get9, c10, get10, c11, get11, make);
    }

    public static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            StreamCodec<? super B, T10> c10, Function<V, T10> get10,
            StreamCodec<? super B, T11> c11, Function<V, T11> get11,
            StreamCodec<? super B, T12> c12, Function<V, T12> get12,
            StreamCodec.Constructor12<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, V> make) {
        return StreamCodec.composite(c1, get1, c2, get2, c3, get3, c4, get4, c5, get5, c6, get6, c7, get7, c8, get8,
                c9, get9, c10, get10, c11, get11, c12, get12, make);
    }
}
