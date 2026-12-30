package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.INetworkManager;
import net.minecraft.NetHandler;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.ServerPlayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.network.registration.NetworkRegistry.Direction;
import net.neoforged.neoforge.network.registration.NetworkRegistry.Registration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.network.PayloadWire.*;

class PayloadPhase2Test {
    record Ping(String text) implements CustomPacketPayload {
        static final Type<Ping> TYPE = new Type<>(Identifier.parse("phase2:ping"));
        public Type<Ping> type() { return TYPE; }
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

    @Test void connectionTypeAndRegistryBuf() throws IOException {
        assertTrue(ConnectionType.NEOFORGE.isNeoForge());
        assertFalse(ConnectionType.NEOFORGE.isVanilla());
        assertFalse(ConnectionType.NEOFORGE.isOther());

        assertTrue(ConnectionType.VANILLA.isVanilla());
        assertFalse(ConnectionType.VANILLA.isNeoForge());
        assertFalse(ConnectionType.VANILLA.isOther());

        assertTrue(ConnectionType.OTHER.isOther());
        assertFalse(ConnectionType.OTHER.isNeoForge());
        assertFalse(ConnectionType.OTHER.isVanilla());

        var defaultOut = new RegistryFriendlyByteBuf(new DataOutputStream(new ByteArrayOutputStream()), HolderLookup.Provider.EMPTY);
        var defaultIn = new RegistryFriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(new byte[0])), HolderLookup.Provider.EMPTY);
        assertEquals(ConnectionType.NEOFORGE, defaultOut.getConnectionType());
        assertEquals(ConnectionType.NEOFORGE, defaultIn.getConnectionType());

        var vanillaOut = new RegistryFriendlyByteBuf(new DataOutputStream(new ByteArrayOutputStream()),
                HolderLookup.Provider.EMPTY, ConnectionType.VANILLA);
        var otherIn = new RegistryFriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(new byte[0])),
                HolderLookup.Provider.EMPTY, ConnectionType.OTHER);
        assertEquals(ConnectionType.VANILLA, vanillaOut.getConnectionType());
        assertEquals(ConnectionType.OTHER, otherIn.getConnectionType());

        var observedEnc = new AtomicReference<ConnectionType>();
        var observedDec = new AtomicReference<ConnectionType>();
        StreamCodec<RegistryFriendlyByteBuf, String> probe = StreamCodec.of(
                (buf, value) -> {
                    observedEnc.set(buf.getConnectionType());
                    buf.writeUtf(value);
                },
                buf -> {
                    observedDec.set(buf.getConnectionType());
                    return buf.readUtf();
                });
        var prefixed = probe.apply(ByteBufCodecs.lengthPrefixed(32));
        var bytes = new ByteArrayOutputStream();
        prefixed.encode(new RegistryFriendlyByteBuf(new DataOutputStream(bytes), HolderLookup.Provider.EMPTY, ConnectionType.OTHER), "hi");
        assertEquals("hi", prefixed.decode(new RegistryFriendlyByteBuf(
                new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),
                HolderLookup.Provider.EMPTY, ConnectionType.VANILLA)));
        assertEquals(ConnectionType.OTHER, observedEnc.get());
        assertEquals(ConnectionType.VANILLA, observedDec.get());
    }

    @Test void connectionAwareCodec() throws IOException {
        StreamCodec<RegistryFriendlyByteBuf, String> neo = StreamCodec.of(
                (buf, v) -> buf.writeUtf("N:" + v),
                RegistryFriendlyByteBuf::readUtf);
        StreamCodec<RegistryFriendlyByteBuf, String> vanilla = StreamCodec.of(
                (buf, v) -> buf.writeUtf("V:" + v),
                RegistryFriendlyByteBuf::readUtf);
        var aware = NeoForgeStreamCodecs.connectionAware(neo, vanilla);

        var neoBytes = new ByteArrayOutputStream();
        aware.encode(new RegistryFriendlyByteBuf(new DataOutputStream(neoBytes), HolderLookup.Provider.EMPTY, ConnectionType.NEOFORGE), "ok");
        assertEquals("N:ok", aware.decode(new RegistryFriendlyByteBuf(
                new DataInputStream(new ByteArrayInputStream(neoBytes.toByteArray())),
                HolderLookup.Provider.EMPTY, ConnectionType.NEOFORGE)));

        var vanBytes = new ByteArrayOutputStream();
        aware.encode(new RegistryFriendlyByteBuf(new DataOutputStream(vanBytes), HolderLookup.Provider.EMPTY, ConnectionType.VANILLA), "ok");
        assertEquals("V:ok", aware.decode(new RegistryFriendlyByteBuf(
                new DataInputStream(new ByteArrayInputStream(vanBytes.toByteArray())),
                HolderLookup.Provider.EMPTY, ConnectionType.VANILLA)));

        var factory = NeoForgeStreamCodecs.connectionAware(type -> type == ConnectionType.OTHER ? null : neo);
        assertThrows(IOException.class, () -> factory.encode(
                new RegistryFriendlyByteBuf(new DataOutputStream(new ByteArrayOutputStream()), HolderLookup.Provider.EMPTY, ConnectionType.OTHER), "x"));
        assertThrows(IOException.class, () -> factory.decode(
                new RegistryFriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(new byte[0])), HolderLookup.Provider.EMPTY, ConnectionType.OTHER)));
    }

    @Test void payloadWireForwardsConnectionType() throws IOException {
        var encType = new AtomicReference<ConnectionType>();
        var decType = new AtomicReference<ConnectionType>();
        StreamCodec<RegistryFriendlyByteBuf, Ping> codec = StreamCodec.of(
                (buf, msg) -> {
                    encType.set(buf.getConnectionType());
                    buf.writeUtf(msg.text());
                },
                buf -> {
                    decType.set(buf.getConnectionType());
                    return new Ping(buf.readUtf());
                });
        var entry = new Registration<>("phase2", Ping.TYPE, codec, "1", true, Direction.CLIENTBOUND,
                HandlerThread.MAIN, null, HandlerThread.MAIN, (p, c) -> {}, false);
        byte[] encoded = encode(entry, new Ping("hello"), PacketFlow.CLIENTBOUND, DATA, ConnectionType.OTHER);
        assertEquals(ConnectionType.OTHER, encType.get());
        var decoded = decode(encoded, DATA, PacketFlow.CLIENTBOUND, Set.of(Ping.TYPE.id()), Map.of(Ping.TYPE.id(), entry), ConnectionType.VANILLA);
        assertEquals(ConnectionType.VANILLA, decType.get());
        assertEquals(new Ping("hello"), decoded.payload());
    }

    @Test void sessionConnectionTypeTransitions() {
        var sent = new ArrayList<Packet250CustomPayload>();
        var session = new PayloadSession(proxyNetwork(sent));
        assertEquals(ConnectionType.VANILLA, session.connectionType());

        session.installTestPlay(Set.of(Ping.TYPE.id()), ConnectionType.NEOFORGE);
        assertEquals(ConnectionType.NEOFORGE, session.connectionType());
        assertTrue(session.hasChannel(Ping.TYPE.id()));

        session.installTestPlay(Set.of(), ConnectionType.OTHER);
        assertEquals(ConnectionType.OTHER, session.connectionType());
        assertFalse(session.hasChannel(Ping.TYPE.id()));
    }

    @Test void contextHelpersAndHandleDispatch() {
        var sent = new ArrayList<Packet250CustomPayload>();
        var network = proxyNetwork(sent);
        var session = new PayloadSession(network);
        session.installTestPlay(Set.of(Ping.TYPE.id()), ConnectionType.NEOFORGE);

        var handled = new ArrayList<Ping>();
        var entry = new Registration<>("phase2", Ping.TYPE,
                ByteBufCodecs.STRING_UTF8.map(Ping::new, Ping::text), "1", true, Direction.CLIENTBOUND,
                HandlerThread.MAIN, null, HandlerThread.MAIN, (msg, ctx) -> handled.add(msg), false);
        Map<Identifier, Registration<?>> table = Map.of(Ping.TYPE.id(), entry);

        IPayloadContext ctx = session.new Context(null, PacketFlow.CLIENTBOUND, s -> {}, Thread.currentThread(), null);
        assertSame(network, ctx.connection());
        assertEquals(ConnectionType.NEOFORGE, ctx.connectionType());
        assertTrue(ctx.hasChannel(Ping.TYPE.id()));
        assertTrue(ctx.hasChannel(Ping.TYPE));
        assertTrue(ctx.hasChannel(new Ping("x")));
        assertFalse(ctx.hasChannel(Identifier.parse("phase2:missing")));

        var internalCtx = (PayloadSession.Context) ctx;
        internalCtx.handle(new Ping("dispatched"), table);
        assertEquals(List.of(new Ping("dispatched")), handled);

        IPayloadContext wrongFlow = session.new Context(null, PacketFlow.SERVERBOUND, s -> {}, Thread.currentThread(), null);
        assertThrows(IllegalArgumentException.class, () -> ((PayloadSession.Context) wrongFlow).handle(new Ping("bad"), table));

        session.close();
        assertThrows(IllegalStateException.class, () -> internalCtx.handle(new Ping("after_close"), table));
    }

    @Test void contextHandleRespectsHandlerThread() throws Exception {
        var sent = new ArrayList<Packet250CustomPayload>();
        var session = new PayloadSession(proxyNetwork(sent));
        session.installTestPlay(Set.of(Ping.TYPE.id()), ConnectionType.NEOFORGE);
        Thread owner = Thread.currentThread();

        var mainThread = new AtomicReference<Thread>();
        var mainEntry = new Registration<>("phase2", Ping.TYPE,
                ByteBufCodecs.STRING_UTF8.map(Ping::new, Ping::text), "1", true, Direction.CLIENTBOUND,
                HandlerThread.MAIN, null, HandlerThread.MAIN, (msg, ctx) -> mainThread.set(Thread.currentThread()), false);
        var mainCtx = session.new Context(null, PacketFlow.CLIENTBOUND, s -> {}, owner, null);
        var callerDone = new CountDownLatch(1);
        var callerError = new AtomicReference<Throwable>();
        Thread.ofVirtual().name("phase2-caller").start(() -> {
            try {
                mainCtx.handle(new Ping("to-main"), Map.of(Ping.TYPE.id(), mainEntry));
            } catch (Throwable ex) {
                callerError.set(ex);
            } finally {
                callerDone.countDown();
            }
        });
        assertTrue(callerDone.await(5, TimeUnit.SECONDS));
        assertNull(callerError.get());
        assertNull(mainThread.get(), "MAIN handler must not run on non-owner thread");
        session.tick();
        assertSame(owner, mainThread.get(), "MAIN handler must run on owner during tick()");

        var netThread = new AtomicReference<Thread>();
        var netDone = new CountDownLatch(1);
        var netEntry = new Registration<>("phase2", Ping.TYPE,
                ByteBufCodecs.STRING_UTF8.map(Ping::new, Ping::text), "1", true, Direction.CLIENTBOUND,
                HandlerThread.NETWORK, null, HandlerThread.NETWORK, (msg, ctx) -> {
                    netThread.set(Thread.currentThread());
                    netDone.countDown();
                }, false);
        mainCtx.handle(new Ping("to-net"), Map.of(Ping.TYPE.id(), netEntry));
        assertTrue(netDone.await(5, TimeUnit.SECONDS));
        assertNotSame(owner, netThread.get(), "NETWORK handler must not run on owner thread");

        session.close();
    }

    @Test void networkRegistryNullSafeHelpers() {
        assertFalse(NetworkRegistry.hasChannel((INetworkManager) null, Ping.TYPE.id()));
        assertFalse(NetworkRegistry.hasChannel((INetworkManager) null, Ping.TYPE));
        assertFalse(NetworkRegistry.hasChannel((NetHandler) null, Ping.TYPE.id()));
        assertFalse(NetworkRegistry.hasChannel((NetHandler) null, Ping.TYPE));
        assertFalse(NetworkRegistry.hasChannel((ServerPlayer) null, Ping.TYPE.id()));
        assertFalse(NetworkRegistry.hasChannel((ServerPlayer) null, Ping.TYPE));

        assertEquals(ConnectionType.VANILLA, NetworkRegistry.connectionType((INetworkManager) null));
        assertEquals(ConnectionType.VANILLA, NetworkRegistry.connectionType((NetHandler) null));
        assertEquals(ConnectionType.VANILLA, NetworkRegistry.connectionType((ServerPlayer) null));

        var proxy = proxyNetwork(new ArrayList<>());
        assertFalse(NetworkRegistry.hasChannel(proxy, Ping.TYPE));
        assertEquals(ConnectionType.VANILLA, NetworkRegistry.connectionType(proxy));
    }

    @Test void preparedBroadcastEncodesOnceForAllRecipients() {
        var encodeCount = new AtomicInteger();
        StreamCodec<RegistryFriendlyByteBuf, Ping> countingCodec = StreamCodec.of(
                (buf, msg) -> {
                    encodeCount.incrementAndGet();
                    buf.writeUtf(msg.text());
                },
                buf -> new Ping(buf.readUtf()));
        var entry = new Registration<>("phase2", Ping.TYPE, countingCodec, "1", true, Direction.CLIENTBOUND,
                HandlerThread.MAIN, null, HandlerThread.MAIN, (msg, ctx) -> {}, false);

        var out1 = new ArrayList<Packet250CustomPayload>();
        var out2 = new ArrayList<Packet250CustomPayload>();
        var out3 = new ArrayList<Packet250CustomPayload>();
        var s1 = new PayloadSession(proxyNetwork(out1));
        var s2 = new PayloadSession(proxyNetwork(out2));
        var s3 = new PayloadSession(proxyNetwork(out3));
        s1.installTestPlay(Set.of(Ping.TYPE.id()), ConnectionType.NEOFORGE);
        s2.installTestPlay(Set.of(Ping.TYPE.id()), ConnectionType.NEOFORGE);
        s3.installTestPlay(Set.of(Ping.TYPE.id()), ConnectionType.NEOFORGE);

        var prepared = PayloadSession.prepare(entry, PacketFlow.CLIENTBOUND, new Ping("broadcast"));
        assertEquals(1, encodeCount.get());

        s1.sendPrepared(prepared);
        s2.sendPrepared(prepared);
        s3.sendPrepared(prepared);

        assertEquals(1, encodeCount.get());
        assertEquals(1, out1.size());
        assertEquals(1, out2.size());
        assertEquals(1, out3.size());
        assertArrayEquals(out1.getFirst().data, out2.getFirst().data);
        assertArrayEquals(out1.getFirst().data, out3.getFirst().data);
        assertEquals(1L, s1.snapshot().traffic().get("PLAY " + Ping.TYPE.id() + " sent"));
        assertEquals(1L, s2.snapshot().traffic().get("PLAY " + Ping.TYPE.id() + " sent"));
        assertEquals(1L, s3.snapshot().traffic().get("PLAY " + Ping.TYPE.id() + " sent"));
    }
}
