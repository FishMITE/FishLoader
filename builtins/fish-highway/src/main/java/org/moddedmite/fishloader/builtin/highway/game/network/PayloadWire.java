package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry.*;

/** Logical messages include the protocol header and identifier in their size budget. */
final class PayloadWire {
    static final int OFFER = 1, ACCEPT = 2, DATA = 3, CONFIG = 5;
    static final int MAX = 30000;
    static final int VERSION = 2;
    private static final StreamCodec<StreamCodec.IO,String> TEXT = ByteBufCodecs.stringUtf8(512);

    record Channel(String version, Direction direction, boolean optional, boolean large) {}
    record Frame(int kind, Map<Identifier,Channel> manifest, CustomPacketPayload payload) {}

    private static final class Limited extends ByteArrayOutputStream {
        private final int limit;
        Limited(int limit) { this.limit = limit; }
        private void check(int n) {
            if (n > limit - count) throw new IllegalArgumentException("Payload exceeds " + limit + " bytes");
        }
        @Override public void write(int b) { check(1); super.write(b); }
        @Override public void write(byte[] b, int off, int len) { check(len); super.write(b, off, len); }
    }

    static Map<Identifier,Channel> manifest(Map<Identifier,Registration<?>> entries) {
        var result = new TreeMap<Identifier,Channel>();
        entries.forEach((id, r) -> result.put(id, new Channel(r.version(), r.direction(), r.optional(), r.largeClientbound())));
        return Collections.unmodifiableMap(result);
    }

    static Set<Identifier> negotiate(Map<Identifier,Channel> local, Map<Identifier,Channel> remote) {
        var ids = new TreeSet<>(local.keySet());
        ids.addAll(remote.keySet());
        var enabled = new HashSet<Identifier>();
        for (var id : ids) {
            var a = local.get(id);
            var b = remote.get(id);
            if (a == null || b == null) {
                if ((a == null ? b : a).optional()) continue;
                throw new IllegalArgumentException("Missing required payload " + id);
            }
            if (!a.version.equals(b.version) || a.direction != b.direction || a.large != b.large)
                throw new IllegalArgumentException("Incompatible payload " + id + " " + a.version + "/" +
                        a.direction + "/large=" + a.large + " vs " + b.version + "/" + b.direction + "/large=" + b.large);
            enabled.add(id);
        }
        return Set.copyOf(enabled);
    }

    static byte[] hello(int kind, Map<Identifier,Channel> channels) throws IOException {
        var bytes = new Limited(MAX);
        var out = new DataOutputStream(bytes);
        out.writeByte(VERSION);
        out.writeByte(kind);
        out.writeShort(channels.size());
        var io = StreamCodec.IO.writing(out);
        for (var e : channels.entrySet()) {
            TEXT.encode(io, e.getKey().toString());
            TEXT.encode(io, e.getValue().version);
            out.writeByte(e.getValue().direction.ordinal() | (e.getValue().large ? 128 : 0));
            out.writeBoolean(e.getValue().optional);
        }
        return bytes.toByteArray();
    }

    static void check(Registration<?> entry, PacketFlow flow) {
        if (entry == null || entry.direction() != Direction.BOTH && !entry.direction().name().equals(flow.name()))
            throw new IllegalArgumentException("Unknown or wrong direction payload " + flow);
    }

    @SuppressWarnings("unchecked")
    static <T extends CustomPacketPayload> byte[] encode(Registration<T> entry, CustomPacketPayload message, PacketFlow flow)
            throws IOException {
        return encode(entry, message, flow, DATA, ConnectionType.NEOFORGE);
    }

    static <T extends CustomPacketPayload> byte[] encode(Registration<T> entry, CustomPacketPayload message,
                                                       PacketFlow flow, int kind) throws IOException {
        return encode(entry, message, flow, kind, ConnectionType.NEOFORGE);
    }

    static <T extends CustomPacketPayload> byte[] encode(Registration<T> entry, CustomPacketPayload message,
                                                       PacketFlow flow, int kind, ConnectionType connectionType)
            throws IOException {
        return encode(entry, message, flow, kind, connectionType, HolderLookup.Provider.builtins());
    }

    @SuppressWarnings("unchecked")
    static <T extends CustomPacketPayload> byte[] encode(Registration<T> entry, CustomPacketPayload message,
                                                       PacketFlow flow, int kind, ConnectionType connectionType,
                                                       HolderLookup.Provider registries)
            throws IOException {
        var bytes = new Limited(flow.isClientbound() ? PayloadParts.LIMIT : MAX);
        var out = new DataOutputStream(bytes);
        out.writeByte(VERSION);
        out.writeByte(kind);
        TEXT.encode(StreamCodec.IO.writing(out), entry.type().id().toString());
        entry.codec().encode(new RegistryFriendlyByteBuf(out, Objects.requireNonNull(registries), connectionType), (T) message);
        return bytes.toByteArray();
    }

    static Frame decode(byte[] bytes, int expected, PacketFlow flow, Set<Identifier> enabled,
                        Map<Identifier,Registration<?>> entries) throws IOException {
        return decode(bytes, expected, flow, enabled, entries, ConnectionType.NEOFORGE, HolderLookup.Provider.builtins());
    }

    static Frame decode(byte[] bytes, int expected, PacketFlow flow, Set<Identifier> enabled,
                        Map<Identifier,Registration<?>> entries, ConnectionType connectionType) throws IOException {
        return decode(bytes, expected, flow, enabled, entries, connectionType, HolderLookup.Provider.builtins());
    }

    static Frame decode(byte[] bytes, int expected, PacketFlow flow, Set<Identifier> enabled,
                        Map<Identifier,Registration<?>> entries, ConnectionType connectionType,
                        HolderLookup.Provider registries) throws IOException {
        int limit = (expected == DATA || expected == CONFIG) && flow == PacketFlow.CLIENTBOUND ? PayloadParts.LIMIT : MAX;
        if (bytes == null || bytes.length > limit) throw new IOException("Invalid payload size");
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readUnsignedByte() != VERSION || in.readUnsignedByte() != expected)
            throw new IOException("Unexpected payload protocol or phase");
        var io = StreamCodec.IO.reading(in);
        Frame frame;
        if (expected == DATA || expected == CONFIG) {
            var id = Identifier.parse(TEXT.decode(io));
            if (!enabled.contains(id)) throw new IOException("Unnegotiated payload " + id);
            var entry = entries.get(id);
            check(entry, flow);
            CustomPacketPayload payload;
            try {
                payload = Objects.requireNonNull(entry.codec().decode(
                        new RegistryFriendlyByteBuf(in, Objects.requireNonNull(registries), connectionType)));
            } catch (IOException | RuntimeException ex) {
                throw new IOException("Decoding " + id + " from " + entry.owner(), ex);
            }
            if (!entry.type().equals(payload.type())) throw new IOException("Decoded type mismatch " + id);
            frame = new Frame(expected, Map.of(), payload);
        } else {
            int count = in.readUnsignedShort();
            var channels = new TreeMap<Identifier,Channel>();
            for (int i = 0; i < count; i++) {
                var id = Identifier.parse(TEXT.decode(io));
                String version = TEXT.decode(io);
                int flags = in.readUnsignedByte();
                int direction = flags & 127;
                if (direction >= Direction.values().length || version.isBlank() || channels.containsKey(id))
                    throw new IOException("Invalid payload declaration " + id);
                channels.put(id, new Channel(version, Direction.values()[direction], ByteBufCodecs.BOOL.decode(io), (flags & 128) != 0));
            }
            frame = new Frame(expected, channels, null);
        }
        if (in.available() != 0) throw new IOException("Trailing payload bytes");
        return frame;
    }
}
