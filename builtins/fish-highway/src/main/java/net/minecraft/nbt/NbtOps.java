package net.minecraft.nbt;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import net.minecraft.*;
import net.minecraft.resources.RegistryOps;

import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** R196 NBT. Compound insertion renames the child, so never insert a caller-owned tag. */
public final class NbtOps implements DynamicOps<NBTBase>, RegistryOps.Context {
    public static final NbtOps INSTANCE = new NbtOps(null);
    private final RegistryOps context;

    private NbtOps(RegistryOps context) {
        this.context = context;
    }

    public static NbtOps withRegistries(RegistryOps context) {
        return new NbtOps(Objects.requireNonNull(context));
    }

    @Override
    public RegistryOps registryContext() { return context; }

    @Override
    public NBTBase empty() { return new NBTTagEnd(); }

    @Override
    public <U> U convertTo(DynamicOps<U> out, NBTBase tag) {
        if (tag instanceof NBTTagEnd) return out.empty();
        if (tag instanceof NBTTagCompound) return convertMap(out, tag);
        if (tag instanceof NBTTagList) return convertList(out, tag);
        if (tag instanceof NBTTagIntArray a) return out.createIntList(IntStream.of(a.intArray));
        if (tag instanceof NBTTagByteArray a) return out.createByteList(ByteBuffer.wrap(a.byteArray.clone()));
        if (tag instanceof NBTTagString s) return out.createString(s.data);
        return out.createNumeric(getNumberValue(tag).getOrThrow());
    }

    @Override
    public DataResult<Number> getNumberValue(NBTBase tag) {
        if (tag instanceof NBTTagByte n) return DataResult.success(n.data);
        if (tag instanceof NBTTagShort n) return DataResult.success(n.data);
        if (tag instanceof NBTTagInt n) return DataResult.success(n.data);
        if (tag instanceof NBTTagLong n) return DataResult.success(n.data);
        if (tag instanceof NBTTagFloat n) return DataResult.success(n.data);
        if (tag instanceof NBTTagDouble n) return DataResult.success(n.data);
        return DataResult.error(() -> "Expected numeric NBT");
    }

    @Override
    public NBTBase createNumeric(Number n) {
        if (n instanceof Byte) return new NBTTagByte("", n.byteValue());
        if (n instanceof Short) return new NBTTagShort("", n.shortValue());
        if (n instanceof Integer) return new NBTTagInt("", n.intValue());
        if (n instanceof Long) return new NBTTagLong("", n.longValue());
        if (n instanceof Float) return new NBTTagFloat("", n.floatValue());
        return new NBTTagDouble("", n.doubleValue());
    }

    @Override
    public DataResult<String> getStringValue(NBTBase tag) {
        return tag instanceof NBTTagString s ? DataResult.success(s.data)
                : DataResult.error(() -> "Expected string NBT");
    }

    @Override
    public NBTBase createString(String value) { return new NBTTagString("", value); }

    @Override
    public DataResult<NBTBase> mergeToMap(NBTBase prefix, MapLike<NBTBase> values) {
        // An empty record (such as Unit) must encode as a compound, never as TAG_End.
        return DynamicOps.super.mergeToMap(prefix instanceof NBTTagEnd ? emptyMap() : prefix, values);
    }

    @Override
    public DataResult<NBTBase> mergeToMap(NBTBase prefix, NBTBase key, NBTBase value) {
        if (!(prefix instanceof NBTTagCompound || prefix instanceof NBTTagEnd)
                || !(key instanceof NBTTagString name) || value instanceof NBTTagEnd) {
            return DataResult.error(() -> "Expected compound, string key and non-end value");
        }
        var result = prefix instanceof NBTTagCompound c ? (NBTTagCompound) c.copy() : new NBTTagCompound();
        result.setTag(name.data, value.copy());
        return DataResult.success(result);
    }

    @Override
    public DataResult<Stream<Pair<NBTBase, NBTBase>>> getMapValues(NBTBase tag) {
        if (!(tag instanceof NBTTagCompound c)) return DataResult.error(() -> "Expected NBT compound");
        Stream.Builder<Pair<NBTBase, NBTBase>> entries = Stream.builder();
        for (Object child : c.getTags()) {
            var value = (NBTBase) child;
            entries.add(Pair.of(createString(value.getName()), value));
        }
        return DataResult.success(entries.build());
    }

    @Override
    public NBTBase createMap(Stream<Pair<NBTBase, NBTBase>> entries) {
        var result = new NBTTagCompound();
        entries.forEachOrdered(entry -> {
            var name = getStringValue(entry.getFirst()).getOrThrow();
            if (entry.getSecond() instanceof NBTTagEnd) throw new IllegalArgumentException("End tag in compound");
            result.setTag(name, entry.getSecond().copy());
        });
        return result;
    }

    @Override
    public NBTBase remove(NBTBase tag, String key) {
        if (!(tag instanceof NBTTagCompound c)) return tag;
        var copy = (NBTTagCompound) c.copy();
        copy.removeTag(key);
        return copy;
    }

    @Override
    public DataResult<Stream<NBTBase>> getStream(NBTBase tag) {
        if (tag instanceof NBTTagList list) {
            return DataResult.success(IntStream.range(0, list.tagCount()).mapToObj(list::tagAt));
        }
        if (tag instanceof NBTTagByteArray a) {
            return DataResult.success(IntStream.range(0, a.byteArray.length).mapToObj(i -> createByte(a.byteArray[i])));
        }
        if (tag instanceof NBTTagIntArray a) return DataResult.success(IntStream.of(a.intArray).mapToObj(this::createInt));
        return DataResult.error(() -> "Expected NBT list");
    }

    @Override
    public NBTBase createByteList(ByteBuffer buffer) {
        byte[] bytes = new byte[buffer.remaining()];
        buffer.duplicate().get(bytes);
        return new NBTTagByteArray("", bytes);
    }

    @Override
    public NBTBase createIntList(IntStream values) { return new NBTTagIntArray("", values.toArray()); }

    @Override
    public DataResult<NBTBase> mergeToList(NBTBase prefix, NBTBase value) {
        return mergeToList(prefix, java.util.List.of(value));
    }

    @Override
    public DataResult<NBTBase> mergeToList(NBTBase prefix, java.util.List<NBTBase> values) {
        if (!(prefix instanceof NBTTagEnd || prefix instanceof NBTTagList
                || prefix instanceof NBTTagIntArray || prefix instanceof NBTTagByteArray)) {
            return DataResult.error(() -> "Expected NBT list prefix");
        }
        Stream<NBTBase> before = prefix instanceof NBTTagEnd ? Stream.empty() : getStream(prefix).getOrThrow();
        try {
            return DataResult.success(createList(Stream.concat(before, values.stream())));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }

    @Override
    public NBTBase createList(Stream<NBTBase> values) {
        var result = new NBTTagList();
        values.forEachOrdered(value -> {
            if (value instanceof NBTTagEnd || result.tagCount() > 0 && result.tagAt(0).getId() != value.getId()) {
                throw new IllegalArgumentException("R196 requires homogeneous non-end NBT lists");
            }
            result.appendTag(value.copy().setName(""));
        });
        return result;
    }
}
