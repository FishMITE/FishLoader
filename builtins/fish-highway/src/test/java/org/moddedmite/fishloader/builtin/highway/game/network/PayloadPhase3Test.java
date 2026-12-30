package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.INetworkManager;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.network.registration.NetworkRegistry.Direction;
import net.neoforged.neoforge.network.registration.NetworkRegistry.Registration;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.network.PayloadWire.*;

class PayloadPhase3Test {
    record Blob(byte[] data) implements CustomPacketPayload {
        static final Type<Blob> TYPE = new Type<>(Identifier.parse("phase3:blob"));
        static final StreamCodec<StreamCodec.IO, Blob> CODEC = ByteBufCodecs.byteArray(PayloadParts.LIMIT).map(Blob::new, Blob::data);
        public Type<Blob> type() { return TYPE; }
    }

    record DynamicEntry(String value) implements CustomPacketPayload {
        static final Type<DynamicEntry> TYPE = new Type<>(Identifier.parse("phase3:dynamic"));
        public Type<DynamicEntry> type() { return TYPE; }
    }

    private static INetworkManager proxyNetwork(List<Packet250CustomPayload> sent) {
        return (INetworkManager) Proxy.newProxyInstance(
                INetworkManager.class.getClassLoader(),
                new Class<?>[]{INetworkManager.class},
                (proxy, method, args) -> {
                    if ("addToSendQueue".equals(method.getName()) && args != null && args[0] instanceof Packet250CustomPayload p) {
                        sent.add(p);
                        return null;
                    }
                    if ("toString".equals(method.getName())) return "ProxyNetwork";
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy == (args == null ? null : args[0]);
                    return null;
                });
    }

    private static INetworkManager proxyAccessNetwork(PayloadSession[] ref) {
        return (INetworkManager) Proxy.newProxyInstance(
                PayloadPhase3Test.class.getClassLoader(),
                new Class<?>[]{INetworkManager.class, PayloadSession.Access.class},
                (proxy, method, args) -> {
                    if ("highway$payloads".equals(method.getName())) return ref[0];
                    if ("toString".equals(method.getName())) return "ProxyAccessNetwork";
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy == (args == null ? null : args[0]);
                    return null;
                });
    }

    @Test void defaultLargeClientboundAcrossPhases() throws Exception {
        var ctor = NetworkRegistry.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        var registry = ctor.newInstance();
        var open = NetworkRegistry.class.getDeclaredMethod("open", String.class, boolean.class);
        open.setAccessible(true);
        var scope = (NetworkRegistry.Scope) open.invoke(registry, "phase3", false);
        var registrar = new PayloadRegistrar(scope, "1");
        assertSame(registrar, registrar.largeClientbound());

        var playC = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:play_c"));
        var playB = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:play_b"));
        var playS = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:play_s"));
        var cfgC = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:cfg_c"));
        var cfgB = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:cfg_b"));
        var cfgS = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:cfg_s"));
        var comC = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:com_c"));
        var comB = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:com_b"));
        var comS = new CustomPacketPayload.Type<Blob>(Identifier.parse("phase3:com_s"));

        StreamCodec<FriendlyByteBuf, Blob> fbbCodec = Blob.CODEC.cast();
        registrar.playToClient(playC, Blob.CODEC);
        registrar.playBidirectional(playB, Blob.CODEC, (b, c) -> {});
        registrar.playToServer(playS, Blob.CODEC, (b, c) -> {});
        registrar.configurationToClient(cfgC, fbbCodec);
        registrar.configurationBidirectional(cfgB, fbbCodec, (b, c) -> {});
        registrar.configurationToServer(cfgS, fbbCodec, (b, c) -> {});
        registrar.commonToClient(comC, fbbCodec);
        registrar.commonBidirectional(comB, fbbCodec, (b, c) -> {});
        registrar.commonToServer(comS, fbbCodec, (b, c) -> {});

        var entriesField = NetworkRegistry.class.getDeclaredField("entries");
        entriesField.setAccessible(true);
        @SuppressWarnings("unchecked")
        var play = (Map<Identifier, Registration<?>>) entriesField.get(registry);
        var configField = NetworkRegistry.class.getDeclaredField("config");
        configField.setAccessible(true);
        @SuppressWarnings("unchecked")
        var config = (Map<Identifier, Registration<?>>) configField.get(registry);

        assertTrue(play.get(playC.id()).largeClientbound());
        assertTrue(play.get(playB.id()).largeClientbound());
        assertFalse(play.get(playS.id()).largeClientbound());
        assertTrue(play.get(comC.id()).largeClientbound());
        assertTrue(play.get(comB.id()).largeClientbound());
        assertFalse(play.get(comS.id()).largeClientbound());

        assertTrue(config.get(cfgC.id()).largeClientbound());
        assertTrue(config.get(cfgB.id()).largeClientbound());
        assertFalse(config.get(cfgS.id()).largeClientbound());
        assertTrue(config.get(comC.id()).largeClientbound());
        assertTrue(config.get(comB.id()).largeClientbound());
        assertFalse(config.get(comS.id()).largeClientbound());
    }

    @Test void version2AndTransparentFragmentationInPlayAndConfig() throws IOException {
        assertEquals(2, PayloadWire.VERSION);

        var entry = new Registration<>("phase3", Blob.TYPE, Blob.CODEC, "1", true, Direction.BOTH,
                HandlerThread.MAIN, (b, c) -> {}, HandlerThread.MAIN, (b, c) -> {}, false);
        var entries = Map.<Identifier, Registration<?>>of(Blob.TYPE.id(), entry);
        var enabled = Set.of(Blob.TYPE.id());

        byte[] big = new byte[80_000];
        for (int i = 0; i < big.length; i++) big[i] = (byte) (i * 31 + 7);
        var blob = new Blob(big);

        for (int kind : new int[]{DATA, CONFIG}) {
            byte[] encoded = encode(entry, blob, PacketFlow.CLIENTBOUND, kind, ConnectionType.NEOFORGE);
            assertTrue(encoded.length > MAX);

            // Version 1 frames must be rejected.
            byte[] v1 = encoded.clone();
            v1[0] = 1;
            assertThrows(IOException.class, () -> decode(v1, kind, PacketFlow.CLIENTBOUND, enabled, entries));

            // Reassemble through PayloadParts just like a real client.
            var parts = new PayloadParts();
            byte[] reassembled = null;
            int offset = 0;
            while (offset < encoded.length) {
                byte[] slice = PayloadParts.slice(encoded, 1, offset);
                assertTrue(slice.length <= MAX);
                reassembled = parts.accept(slice, PacketFlow.CLIENTBOUND, 0);
                offset = PayloadParts.advance(offset);
            }
            assertNotNull(reassembled);
            var decoded = (Blob) decode(reassembled, kind, PacketFlow.CLIENTBOUND, enabled, entries).payload();
            assertArrayEquals(big, decoded.data());

            // SERVERBOUND remains strictly capped at MAX.
            assertThrows(IllegalArgumentException.class,
                    () -> encode(entry, blob, PacketFlow.SERVERBOUND, kind, ConnectionType.NEOFORGE));
        }
    }

    @Test void sessionFlushesFragmentedConfigPayload() throws IOException {
        var sent = new ArrayList<Packet250CustomPayload>();
        var session = new PayloadSession(proxyNetwork(sent));
        session.installTestConfig(Set.of(Blob.TYPE.id()), ConnectionType.NEOFORGE);

        var entry = new Registration<>("phase3", Blob.TYPE, Blob.CODEC, "1", true, Direction.CLIENTBOUND,
                HandlerThread.MAIN, null, HandlerThread.MAIN, (b, c) -> {}, true);
        byte[] big = new byte[80_000];
        for (int i = 0; i < big.length; i++) big[i] = (byte) (i * 17 + 3);

        session.sendConfigEntry(entry, PacketFlow.CLIENTBOUND, new Blob(big));
        assertTrue(session.hasPendingOutbound());
        assertTrue(sent.isEmpty());

        int ticks = 0;
        while (session.hasPendingOutbound() && ticks < 16) {
            session.tick();
            ticks++;
        }
        assertFalse(session.hasPendingOutbound());
        assertTrue(sent.size() >= 3);

        var parts = new PayloadParts();
        byte[] reassembled = null;
        for (var packet : sent) {
            assertTrue(packet.data.length <= MAX);
            reassembled = parts.accept(packet.data, PacketFlow.CLIENTBOUND, 0);
        }
        assertNotNull(reassembled);
        var decoded = (Blob) decode(reassembled, CONFIG, PacketFlow.CLIENTBOUND,
                Set.of(Blob.TYPE.id()), Map.of(Blob.TYPE.id(), entry)).payload();
        assertArrayEquals(big, decoded.data());
        assertEquals(1L, session.snapshot().traffic().get("CONFIGURATION " + Blob.TYPE.id() + " sent"));
    }

    @Test void dynamicRegistryProviderPassthrough() throws IOException {
        ResourceKey<Registry<String>> regKey = ResourceKey.createRegistryKey(Identifier.parse("phase3:dyn_reg"));
        var reg = new MappedRegistry<>(regKey);
        Registry.register(reg, Identifier.parse("phase3:first"), "FIRST");
        Registry.register(reg, Identifier.parse("phase3:second"), "SECOND");
        reg.freeze();
        var provider = HolderLookup.Provider.create(reg);

        StreamCodec<RegistryFriendlyByteBuf, DynamicEntry> codec =
                ByteBufCodecs.registry(regKey).map(DynamicEntry::new, DynamicEntry::value);
        var entry = new Registration<>("phase3", DynamicEntry.TYPE, codec, "1", true, Direction.CLIENTBOUND,
                HandlerThread.MAIN, null, HandlerThread.MAIN, (m, c) -> {}, true);
        var entries = Map.<Identifier, Registration<?>>of(DynamicEntry.TYPE.id(), entry);
        var enabled = Set.of(DynamicEntry.TYPE.id());
        var msg = new DynamicEntry("SECOND");

        byte[] encoded = encode(entry, msg, PacketFlow.CLIENTBOUND, DATA, ConnectionType.NEOFORGE, provider);
        var decoded = (DynamicEntry) decode(encoded, DATA, PacketFlow.CLIENTBOUND, enabled, entries,
                ConnectionType.NEOFORGE, provider).payload();
        assertEquals(msg, decoded);

        assertThrows(IllegalArgumentException.class,
                () -> encode(entry, msg, PacketFlow.CLIENTBOUND, DATA, ConnectionType.NEOFORGE, HolderLookup.Provider.EMPTY));
        assertThrows(IOException.class,
                () -> decode(encoded, DATA, PacketFlow.CLIENTBOUND, enabled, entries,
                        ConnectionType.NEOFORGE, HolderLookup.Provider.EMPTY));

        var prepared = PayloadSession.prepare(entry, PacketFlow.CLIENTBOUND, msg, provider);
        assertEquals(msg, decode(prepared.bytes(), DATA, PacketFlow.CLIENTBOUND, enabled, entries,
                ConnectionType.NEOFORGE, provider).payload());

        var sent = new ArrayList<Packet250CustomPayload>();
        var session = new PayloadSession(proxyNetwork(sent));
        session.installTestRegistries(provider);
        session.installTestConfig(enabled, ConnectionType.NEOFORGE);
        session.sendConfigEntry(entry, PacketFlow.CLIENTBOUND, msg);
        assertEquals(1, sent.size());
        assertEquals(msg, decode(sent.getFirst().data, CONFIG, PacketFlow.CLIENTBOUND, enabled, entries,
                ConnectionType.NEOFORGE, provider).payload());
    }

    @Test void registerConfigurationTasksEventHelpers() {
        var plain = new RegisterConfigurationTasksEvent(proxyNetwork(new ArrayList<>()));
        assertEquals(ConnectionType.VANILLA, plain.getConnectionType());
        assertFalse(plain.hasChannel(Blob.TYPE.id()));
        assertFalse(plain.hasChannel(Blob.TYPE));
        assertFalse(plain.hasChannel(new Blob(new byte[0])));
        assertThrows(NullPointerException.class, () -> plain.register(null));

        var ref = new PayloadSession[1];
        var network = proxyAccessNetwork(ref);
        ref[0] = new PayloadSession(network);
        ref[0].installTestConfig(Set.of(Blob.TYPE.id()), ConnectionType.NEOFORGE);

        var event = new RegisterConfigurationTasksEvent(network);
        assertSame(network, event.getListener());
        assertSame(network, event.getConnection());
        assertEquals(ConnectionType.NEOFORGE, event.getConnectionType());
        assertTrue(event.hasChannel(Blob.TYPE.id()));
        assertTrue(event.hasChannel(Blob.TYPE));
        assertTrue(event.hasChannel(new Blob(new byte[0])));
        assertFalse(event.hasChannel(DynamicEntry.TYPE));
    }
}
