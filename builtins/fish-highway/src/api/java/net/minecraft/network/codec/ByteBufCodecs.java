package net.minecraft.network.codec;

import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.holdersets.*;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;

/** Minecraft wire primitives adapted to the R196 data streams. */
public final class ByteBufCodecs {
    private ByteBufCodecs() {}

    public static final StreamCodec<StreamCodec.IO, Integer> VAR_INT =
            StreamCodec.ofIO(ByteBufCodecs::writeVarInt, ByteBufCodecs::readVarInt);
    public static final StreamCodec<StreamCodec.IO, Boolean> BOOL = StreamCodec.ofIO(DataOutput::writeBoolean, in -> {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IOException("Invalid boolean");
        return value == 1;
    });
    public static final StreamCodec<StreamCodec.IO, String> STRING_UTF8 = stringUtf8(32767);

    public static final StreamCodec<StreamCodec.IO, Integer> INT = StreamCodec.ofIO(DataOutput::writeInt, DataInput::readInt);
    public static final StreamCodec<StreamCodec.IO, Long> LONG = StreamCodec.ofIO(DataOutput::writeLong, DataInput::readLong);

    public static <B extends StreamCodec.IO, T> StreamCodec<B, java.util.Optional<T>> optional(StreamCodec<B, T> codec) {
        return StreamCodec.of((buf, value) -> {
            BOOL.encode(buf, value.isPresent());
            if (value.isPresent()) codec.encode(buf, value.get());
        }, buf -> BOOL.decode(buf) ? java.util.Optional.of(codec.decode(buf)) : java.util.Optional.empty());
    }

    public static <B extends StreamCodec.IO, T> StreamCodec<B, java.util.List<T>> list(StreamCodec<B, T> codec, int max) {
        if (max < 0) throw new IllegalArgumentException("Negative list limit");
        return StreamCodec.of((buf, values) -> {
            if (values.size() > max) throw new IOException("List too long");
            VAR_INT.encode(buf, values.size());
            for (T value : values) codec.encode(buf, value);
        }, buf -> {
            int count = VAR_INT.decode(buf);
            if (count < 0 || count > max) throw new IOException("Invalid list length");
            var values = new java.util.ArrayList<T>();
            for (int i = 0; i < count; i++) values.add(codec.decode(buf));
            return java.util.List.copyOf(values);
        });
    }

    /** A bounded fallback for registered types without a dedicated binary representation. */
    public static <T> StreamCodec<RegistryFriendlyByteBuf,T> fromCodecWithRegistries(com.mojang.serialization.Codec<T> codec) {
        var text = stringUtf8(1 << 20);
        return StreamCodec.of((buf, value) -> {
            var ops = net.minecraft.resources.RegistryOps.forLookup(buf.registryAccess());
            text.encode(buf, codec.encodeStart(ops, value).getOrThrow(IOException::new).toString());
        }, buf -> {
            var ops = net.minecraft.resources.RegistryOps.forLookup(buf.registryAccess());
            var json = com.google.gson.JsonParser.parseString(text.decode(buf));
            return codec.parse(ops, json).getOrThrow(IOException::new);
        });
    }

    /** Keep the set expression on the wire so a retained tag remains live after a reload. */
    public static <T> StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> holderSet(ResourceKey<? extends Registry<T>> key) {
        return holderSet(key, 0);
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> holderSet(
            ResourceKey<? extends Registry<T>> key, int depth) {
        var types = NeoForgeRegistries.HOLDER_SET_TYPES;
        return StreamCodec.of((buf, set) -> {
            if (depth > 64) throw new IOException("Holder set nesting exceeds 64");
            var registry = buf.registryAccess().registryOrThrow(key);
            if (set instanceof ICustomHolderSet<T> custom) {
                if (set instanceof AnyHolderSet<T> any && any.registry() != registry
                        || set instanceof NotHolderSet<T> not && not.registry() != registry)
                    throw new IOException("Foreign holder set");
                buf.writeVarInt(2);
                buf.writeIdentifier(types.getResourceKeyOrThrow(custom.type()).identifier());
                @SuppressWarnings("unchecked")
                var codec = (StreamCodec<RegistryFriendlyByteBuf, ICustomHolderSet<T>>)
                        custom.type().makeStreamCodec(registry, holderSet(key, depth + 1));
                codec.encode(buf, custom);
            } else if (set instanceof HolderSet.Named<T> named) {
                if (!named.belongsTo(registry) || registry.getTag(named.key()).isEmpty()) throw new IOException("Foreign tag");
                buf.writeVarInt(1);
                buf.writeIdentifier(named.key().identifier());
            } else {
                if (set.size() > 65536) throw new IOException("Too many holders");
                buf.writeVarInt(0);
                buf.writeVarInt(set.size());
                for (var holder : set) {
                    var name = holder.unwrapKey().orElseThrow(() -> new IOException("Direct holder"));
                    if (registry.getHolder(name).orElse(null) != holder.getDelegate()) throw new IOException("Foreign holder");
                    buf.writeIdentifier(registry.resolve(name).identifier());
                }
            }
        }, buf -> {
            if (depth > 64) throw new IOException("Holder set nesting exceeds 64");
            var registry = buf.registryAccess().registryOrThrow(key);
            return switch (buf.readVarInt()) {
                case 0 -> {
                    int count = buf.readVarInt();
                    if (count < 0 || count > 65536) throw new IOException("Invalid holder count");
                    var holders = new java.util.ArrayList<Holder<T>>();
                    for (int i = 0; i < count; i++)
                        holders.add(registry.getHolder(buf.readIdentifier()).orElseThrow(() -> new IOException("Unknown holder")));
                    yield HolderSet.direct(holders);
                }
                case 1 -> registry.getTag(TagKey.create(key, buf.readIdentifier())).orElseThrow(() -> new IOException("Unknown tag"));
                case 2 -> types.getOptional(buf.readIdentifier()).orElseThrow(() -> new IOException("Unknown holder set type"))
                        .makeStreamCodec(registry, holderSet(key, depth + 1)).decode(buf);
                default -> throw new IOException("Unknown holder set encoding");
            };
        });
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

    public static StreamCodec<StreamCodec.IO, String> stringUtf8(int maxChars) {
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
}
