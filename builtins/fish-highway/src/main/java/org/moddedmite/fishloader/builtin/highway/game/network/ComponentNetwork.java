package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.network.VarInt;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.io.*;
import java.util.HashSet;
import java.util.TreeMap;

import static net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;

/** Each stack is independently framed so a bad stream codec cannot consume the next packet. */
public final class ComponentNetwork {
    private static final int MAX_BYTES = 65535;
    private static final int MAX_ENTRIES = 256;
    private static final StreamCodec<StreamCodec.IO, String> NAME = ByteBufCodecs.stringUtf8(512);
    private static final byte[] EMPTY = new byte[0];

    private ComponentNetwork() {}

    private static final class LimitedBuffer extends ByteArrayOutputStream {
        private void check(int length) {
            if (length > MAX_BYTES - count) throw new IllegalArgumentException("Component payload too large");
        }

        @Override public void write(int value) {
            check(1);
            super.write(value);
        }

        @Override public void write(byte[] bytes, int offset, int length) {
            check(length);
            super.write(bytes, offset, length);
        }
    }

    // Defaults never appear in a stack patch, so they must agree at login.
    static byte[] defaults(DataComponentMap prototype) {
        if (prototype.isEmpty()) return EMPTY;
        var patch = DataComponentPatch.builder();
        for (var entry : prototype) addDefault(patch, entry);
        try {
            return payload(patch.build());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot encode synchronized item defaults", e);
        }
    }

    private static <T> void addDefault(DataComponentPatch.Builder patch, TypedDataComponent<T> entry) {
        patch.set(entry.type(), entry.value());
    }

    private static byte[] payload(DataComponentPatch patch) throws IOException {
        if (patch.isEmpty()) return EMPTY;
        var entries = new TreeMap<String, DataComponentType<?>>();
        for (var entry : patch.entrySet()) {
            var type = entry.getKey();
            if (type.streamCodec() == null) continue;
            var id = DATA_COMPONENT_TYPE.getKey(type);
            if (id == null) throw new IOException("Unregistered synchronized component");
            entries.put(id.toString(), type);
            if (entries.size() > MAX_ENTRIES) throw new IOException("Too many components");
        }
        if (entries.isEmpty()) return EMPTY;
        var bytes = new LimitedBuffer();
        var io = StreamCodec.IO.writing(new DataOutputStream(bytes));
        for (var entry : entries.entrySet()) {
            try {
                NAME.encode(io, entry.getKey());
                encode(io, entry.getValue(), patch);
            } catch (IOException | RuntimeException e) {
                throw new IOException("Cannot encode component " + entry.getKey(), e);
            }
        }
        return bytes.toByteArray();
    }

    private static <T> void encode(StreamCodec.IO io, DataComponentType<T> type, DataComponentPatch patch) throws IOException {
        var change = patch.get(type);
        ByteBufCodecs.BOOL.encode(io, change.isPresent());
        if (change.isPresent()) type.streamCodec().encode(io, change.get());
    }

    public static int size(DataComponentPatch patch) {
        try {
            int length = payload(patch).length;
            return length + (length < 128 ? 1 : length < 16384 ? 2 : 3);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static void write(DataOutput out, DataComponentPatch patch) throws IOException {
        byte[] bytes = payload(patch);
        VarInt.write(out, bytes.length);
        out.write(bytes);
    }

    public static DataComponentPatch read(DataInput in) throws IOException {
        int size = VarInt.read(in);
        if (size == 0) return DataComponentPatch.EMPTY;
        if (size < 0 || size > MAX_BYTES) throw new IOException("Invalid component payload size " + size);
        byte[] bytes = new byte[size];
        in.readFully(bytes);
        var input = new DataInputStream(new ByteArrayInputStream(bytes));
        var io = StreamCodec.IO.reading(input);
        var seen = new HashSet<DataComponentType<?>>();
        var patch = DataComponentPatch.builder();
        while (input.available() > 0) {
            if (seen.size() >= MAX_ENTRIES) throw new IOException("Too many components");
            String name = NAME.decode(io);
            var id = Identifier.tryParse(name);
            if (id == null || !id.toString().equals(name)) throw new IOException("Invalid component name " + name);
            var type = DATA_COMPONENT_TYPE.getValue(id);
            if (type == null || type.streamCodec() == null || !seen.add(type)) {
                throw new IOException("Unknown, unsynchronized or duplicate component " + name);
            }
            try {
                if (ByteBufCodecs.BOOL.decode(io)) decode(io, type, patch);
                else patch.remove(type);
            } catch (IOException | RuntimeException e) {
                throw new IOException("Cannot decode component " + name, e);
            }
        }
        return patch.build();
    }

    private static <T> void decode(StreamCodec.IO io, DataComponentType<T> type, DataComponentPatch.Builder patch)
            throws IOException {
        patch.set(type, type.streamCodec().decode(io));
    }
}
