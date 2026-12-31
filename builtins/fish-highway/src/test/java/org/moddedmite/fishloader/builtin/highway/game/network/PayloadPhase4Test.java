package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PayloadPhase4Test {
    private static HolderLookup.Provider dynamicProvider(ResourceKey<Registry<String>> regKey) {
        var reg = new MappedRegistry<>(regKey);
        Registry.register(reg, Identifier.parse("phase4:alpha"), "ALPHA");
        Registry.register(reg, Identifier.parse("phase4:beta"), "BETA");
        reg.freeze();
        return HolderLookup.Provider.create(reg);
    }

    @Test void attachmentSyncHandlerUsesRegistryFriendlyByteBuf() throws IOException {
        ResourceKey<Registry<String>> regKey = ResourceKey.createRegistryKey(Identifier.parse("phase4:elements"));
        var provider = dynamicProvider(regKey);
        var holder = new AttachmentHolder() {};

        // 1. Registry-aware StreamCodec<RegistryFriendlyByteBuf, String>
        var regType = AttachmentType.builder(() -> "ALPHA")
                .sync(ByteBufCodecs.registry(regKey))
                .build();
        var bytes = new ByteArrayOutputStream();
        regType.syncHandler().write(new RegistryFriendlyByteBuf(new DataOutputStream(bytes), provider, ConnectionType.NEOFORGE),
                "BETA", true);
        var decoded = regType.syncHandler().read(holder,
                new RegistryFriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),
                        provider, ConnectionType.NEOFORGE),
                null);
        assertEquals("BETA", decoded);

        // 2. Legacy StreamCodec<StreamCodec.IO, Integer> remains source-compatible with filter
        var filteredType = AttachmentType.builder(() -> 0)
                .sync((owner, player) -> owner == player, ByteBufCodecs.VAR_INT)
                .build();
        assertTrue(filteredType.syncHandler().sendToPlayer(holder, holder));
        assertFalse(filteredType.syncHandler().sendToPlayer(holder, new AttachmentHolder() {}));
        var intBytes = new ByteArrayOutputStream();
        filteredType.syncHandler().write(new RegistryFriendlyByteBuf(new DataOutputStream(intBytes),
                HolderLookup.Provider.EMPTY, ConnectionType.NEOFORGE), 12345, false);
        assertEquals(12345, filteredType.syncHandler().read(holder,
                new RegistryFriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(intBytes.toByteArray())),
                        HolderLookup.Provider.EMPTY, ConnectionType.NEOFORGE), 0));

        // 3. Custom AttachmentSyncHandler observes ConnectionType and registryAccess()
        var writeConn = new AtomicReference<ConnectionType>();
        var readConn = new AtomicReference<ConnectionType>();
        var writeAccess = new AtomicReference<HolderLookup.Provider>();
        var readAccess = new AtomicReference<HolderLookup.Provider>();
        var customHandler = new AttachmentSyncHandler<String>() {
            @Override
            public void write(RegistryFriendlyByteBuf buffer, String value, boolean initialSync) throws IOException {
                writeConn.set(buffer.getConnectionType());
                writeAccess.set(buffer.registryAccess());
                buffer.writeUtf(value);
            }

            @Override
            public String read(IAttachmentHolder h, RegistryFriendlyByteBuf buffer, String previous) throws IOException {
                readConn.set(buffer.getConnectionType());
                readAccess.set(buffer.registryAccess());
                return buffer.readUtf();
            }
        };
        var customBytes = new ByteArrayOutputStream();
        customHandler.write(new RegistryFriendlyByteBuf(new DataOutputStream(customBytes), provider, ConnectionType.OTHER),
                "ok", true);
        assertEquals("ok", customHandler.read(holder,
                new RegistryFriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(customBytes.toByteArray())),
                        provider, ConnectionType.VANILLA), null));
        assertEquals(ConnectionType.OTHER, writeConn.get());
        assertEquals(ConnectionType.VANILLA, readConn.get());
        assertSame(provider, writeAccess.get());
        assertSame(provider, readAccess.get());
    }

    @Test void complexSpawnCaptureApplyAndBounds() throws IOException {
        ResourceKey<Registry<String>> regKey = ResourceKey.createRegistryKey(Identifier.parse("phase4:spawn_reg"));
        var provider = dynamicProvider(regKey);
        var regCodec = ByteBufCodecs.registry(regKey);

        final class ComplexEntity implements IEntityWithComplexSpawn {
            String element;
            int power;
            ConnectionType observedWrite;
            ConnectionType observedRead;

            @Override
            public void writeSpawnData(RegistryFriendlyByteBuf buffer) throws IOException {
                observedWrite = buffer.getConnectionType();
                regCodec.encode(buffer, element);
                buffer.writeVarInt(power);
            }

            @Override
            public void readSpawnData(RegistryFriendlyByteBuf buffer) throws IOException {
                observedRead = buffer.getConnectionType();
                element = regCodec.decode(buffer);
                power = buffer.readVarInt();
            }
        }

        var source = new ComplexEntity();
        source.element = "BETA";
        source.power = 9001;
        byte[] captured = SpawnPayload.captureComplex(source, provider, ConnectionType.NEOFORGE);
        assertEquals(ConnectionType.NEOFORGE, source.observedWrite);

        var target = new ComplexEntity();
        SpawnPayload.applyComplex(target, captured, provider, ConnectionType.OTHER);
        assertEquals(ConnectionType.OTHER, target.observedRead);
        assertEquals("BETA", target.element);
        assertEquals(9001, target.power);

        // Trailing bytes rejected
        byte[] trailing = new byte[captured.length + 1];
        System.arraycopy(captured, 0, trailing, 0, captured.length);
        assertThrows(IllegalArgumentException.class,
                () -> SpawnPayload.applyComplex(new ComplexEntity(), trailing, provider, ConnectionType.NEOFORGE));

        // Overflow rejected
        IEntityWithComplexSpawn huge = new IEntityWithComplexSpawn() {
            @Override public void writeSpawnData(RegistryFriendlyByteBuf buffer) throws IOException {
                buffer.output().write(new byte[IEntityWithComplexSpawn.MAX_BYTES + 1]);
            }
            @Override public void readSpawnData(RegistryFriendlyByteBuf buffer) {}
        };
        assertThrows(IllegalArgumentException.class,
                () -> SpawnPayload.captureComplex(huge, provider, ConnectionType.NEOFORGE));

        // Wire helpers round-trip and enforce MAX_BYTES
        var mobWire = new ByteArrayOutputStream();
        SpawnPayload.writeComplexBytes(captured, new DataOutputStream(mobWire));
        assertArrayEquals(captured, SpawnPayload.readComplexBytes(
                new DataInputStream(new ByteArrayInputStream(mobWire.toByteArray()))));

        byte[] tooBig = new byte[IEntityWithComplexSpawn.MAX_BYTES + 1];
        assertThrows(IOException.class, () -> SpawnPayload.writeComplexBytes(tooBig,
                new DataOutputStream(new ByteArrayOutputStream())));
        var badLen = new ByteArrayOutputStream();
        new DataOutputStream(badLen).writeShort(IEntityWithComplexSpawn.MAX_BYTES + 1);
        assertThrows(IOException.class, () -> SpawnPayload.readComplexBytes(
                new DataInputStream(new ByteArrayInputStream(badLen.toByteArray()))));

        // SpawnPayload legacy wire layout remains compatible
        var frame = new ByteArrayOutputStream();
        var dout = new DataOutputStream(frame);
        dout.writeInt(-1);
        dout.writeByte(0);
        dout.writeShort(captured.length);
        dout.write(captured);
        var parsed = SpawnPayload.read(new DataInputStream(new ByteArrayInputStream(frame.toByteArray())));
        assertEquals(7 + captured.length, parsed.size());
        var reencoded = new ByteArrayOutputStream();
        parsed.write(new DataOutputStream(reencoded));
        assertArrayEquals(frame.toByteArray(), reencoded.toByteArray());
    }

    @Test void builtinAttachmentPayloadLimitIsOneMiB() throws Exception {
        var limitsField = BuiltinPayload.class.getDeclaredField("LIMITS");
        limitsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        var limits = (java.util.Map<String, Integer>) limitsField.get(null);
        assertEquals(1048400, limits.get("fish:attachments"));

        var id = Identifier.parse("fish:attachments");
        var type = new net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<BuiltinPayload>(id);
        int limit = limits.get("fish:attachments");
        net.minecraft.network.codec.StreamCodec<net.minecraft.network.codec.StreamCodec.IO, BuiltinPayload> codec =
                net.minecraft.network.codec.StreamCodec.ofIO((out, payload) -> {
                    if (payload.bytes().length > limit) throw new IOException("Oversized fish:attachments");
                    out.writeInt(payload.bytes().length);
                    out.write(payload.bytes());
                }, in -> {
                    int size = in.readInt();
                    if (size < 0 || size > limit) throw new IOException("Invalid size");
                    byte[] bytes = new byte[size];
                    in.readFully(bytes);
                    return new BuiltinPayload(type, bytes);
                });
        var entry = new net.neoforged.neoforge.network.registration.NetworkRegistry.Registration<>(
                "fish-highway", type, codec, "1", true,
                net.neoforged.neoforge.network.registration.NetworkRegistry.Direction.CLIENTBOUND,
                net.neoforged.neoforge.network.registration.HandlerThread.MAIN, null,
                net.neoforged.neoforge.network.registration.HandlerThread.MAIN, (p, c) -> {}, true);
        var playField = net.neoforged.neoforge.network.registration.NetworkRegistry.class.getDeclaredField("play");
        playField.setAccessible(true);
        var previous = playField.get(null);
        playField.set(null, java.util.Map.of(id, entry));
        try {
            var sent = new java.util.ArrayList<net.minecraft.Packet250CustomPayload>();
            var network = (net.minecraft.INetworkManager) java.lang.reflect.Proxy.newProxyInstance(
                    net.minecraft.INetworkManager.class.getClassLoader(),
                    new Class<?>[]{net.minecraft.INetworkManager.class},
                    (proxy, method, args) -> {
                        if ("addToSendQueue".equals(method.getName()) && args != null
                                && args[0] instanceof net.minecraft.Packet250CustomPayload p) {
                            sent.add(p);
                            return null;
                        }
                        if ("toString".equals(method.getName())) return "ProxyNetwork";
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        if ("equals".equals(method.getName())) return proxy == (args == null ? null : args[0]);
                        return null;
                    });
            var session = new PayloadSession(network);
            session.installTestPlay(java.util.Set.of(id), ConnectionType.NEOFORGE);
            assertTrue(BuiltinPayload.send(session, "fish:attachments", new byte[60_000]));
            assertTrue(session.hasPendingOutbound());
            assertFalse(BuiltinPayload.send(session, "fish:attachments", new byte[1048401]));
            session.close();
        } finally {
            playField.set(null, previous);
        }
    }

    @Test void reloadSnapshotUsesExtendedSendQueueCapacity() throws Exception {
        var id = Identifier.parse(org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync.DATA);
        var type = new net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<BuiltinPayload>(id);
        net.minecraft.network.codec.StreamCodec<net.minecraft.network.codec.StreamCodec.IO, BuiltinPayload> codec =
                net.minecraft.network.codec.StreamCodec.ofIO((out, payload) -> {
                    out.writeInt(payload.bytes().length);
                    out.write(payload.bytes());
                }, in -> {
                    byte[] bytes = new byte[in.readInt()];
                    in.readFully(bytes);
                    return new BuiltinPayload(type, bytes);
                });
        var entry = new net.neoforged.neoforge.network.registration.NetworkRegistry.Registration<>(
                "fish-highway", type, codec, "1", true,
                net.neoforged.neoforge.network.registration.NetworkRegistry.Direction.CLIENTBOUND,
                net.neoforged.neoforge.network.registration.HandlerThread.MAIN, null,
                net.neoforged.neoforge.network.registration.HandlerThread.MAIN, (p, c) -> {}, true);
        var playField = net.neoforged.neoforge.network.registration.NetworkRegistry.class.getDeclaredField("play");
        playField.setAccessible(true);
        var previous = playField.get(null);
        playField.set(null, java.util.Map.of(id, entry));
        try {
            var network = (net.minecraft.INetworkManager) java.lang.reflect.Proxy.newProxyInstance(
                    net.minecraft.INetworkManager.class.getClassLoader(),
                    new Class<?>[]{net.minecraft.INetworkManager.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "ProxyNetwork";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == (args == null ? null : args[0]);
                        default -> null;
                    });
            var session = new PayloadSession(network);
            session.installTestPlay(java.util.Set.of(id), ConnectionType.NEOFORGE);
            // Push queued bytes past 2 MiB while still <= 2 MiB before the final frame, exercising snapshot=true.
            session.send(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, new BuiltinPayload(type, new byte[700_000]));
            session.send(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, new BuiltinPayload(type, new byte[700_000]));
            session.send(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, new BuiltinPayload(type, new byte[750_000]));
            assertTrue(session.hasPendingOutbound());
            session.close();
        } finally {
            playField.set(null, previous);
        }
    }
}
