package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import net.neoforged.neoforge.network.registration.HandlerThread;
import java.util.function.*;
import net.minecraft.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.ConnectionProtocol;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import static org.moddedmite.fishloader.builtin.highway.game.network.PayloadWire.*;

/** One session per network manager. R196 queues Packet250 for the receiving game thread. */
public final class PayloadSession {
    final BookEdit.Draft books = new BookEdit.Draft();
    public static final String CHANNEL = "fish:payload";
    public interface Access { PayloadSession highway$payloads(); }
    public static PayloadSession of(INetworkManager network) { return ((Access) network).highway$payloads(); }

    private enum Phase { NEW, WAITING, AGREED, PLAY, CLOSING, CLOSED }
    private volatile Phase phase = Phase.NEW;
    private volatile ConnectionType connectionType = ConnectionType.VANILLA;
    private volatile HolderLookup.Provider registryOverride;
    private Set<Identifier> enabled = Set.of();
    private final INetworkManager network;
    private final PayloadReport.Traffic traffic = new PayloadReport.Traffic();

    public ConnectionType connectionType() { return connectionType; }

    static HolderLookup.Provider registriesFor(PacketFlow flow, boolean sending) {
        boolean serverSide = (sending && flow.isClientbound()) || (!sending && flow.isServerbound());
        return serverSide ? HighwayResourceReload.currentRegistries() : HighwayResourceReload.clientRegistries();
    }

    private HolderLookup.Provider registries(PacketFlow flow, boolean sending) {
        var override = registryOverride;
        return override != null ? override : registriesFor(flow, sending);
    }

    void installTestRegistries(HolderLookup.Provider provider) {
        this.registryOverride = provider;
    }

    synchronized void installTestConfig(Set<Identifier> channels, ConnectionType type) {
        configuration = Set.copyOf(channels);
        connectionType = Objects.requireNonNull(type);
        phase = Phase.AGREED;
    }

    synchronized boolean hasPendingOutbound() { return !outbound.isEmpty(); }

    synchronized void installTestPlay(Set<Identifier> channels, ConnectionType type) {
        enabled = Set.copyOf(channels);
        connectionType = Objects.requireNonNull(type);
        phase = Phase.PLAY;
    }

    synchronized PayloadReport.Connection snapshot() {
        var channels = new TreeSet<String>();
        enabled.forEach(id -> channels.add("PLAY " + id));
        configuration.forEach(id -> channels.add("CONFIGURATION " + id));
        return new PayloadReport.Connection(phase.name(), channels, traffic.snapshot(), queued);
    }

    private final ConfigurationQueue tasks = new ConfigurationQueue();
    private final ConfigSync settings = new ConfigSync();
    private final WorldgenSync worldgen = new WorldgenSync();
    public org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout worldgenLayout() {
        return worldgen.layout();
    }
    public synchronized boolean canRestoreDimension(int id) {
        var layout = worldgen.layout();
        return phase==Phase.PLAY && layout!=null && layout.dimensions().containsKey(id);
    }

    public synchronized boolean canSwitchDimension(int source,int destination) {
        // Vanilla dimensions have no extension table entry, but still need a fresh stream epoch.
        return phase==Phase.PLAY && worldgen.layout()!=null && worldgen.stream.ready(source)
                && (destination>=-2 && destination<=1 || canRestoreDimension(destination));
    }

    public synchronized void retireColumns() {
        worldgen.stream.reset(null,null);
    }
    public void switchDimension(int dimension) {
        if (worldgen.layout()!=null) send(PacketFlow.CLIENTBOUND,worldgen.switchTo(dimension));
    }
    public synchronized boolean hasAppliedColumn(int dimension,int x,int z) {
        return phase==Phase.PLAY && worldgen.stream.ready(dimension) && worldgen.stream.watched(x,z);
    }

    public synchronized void streamChunks(ServerPlayer player) {
        if (phase==Phase.PLAY && queued < PayloadParts.LIMIT)
            worldgen.stream.tick(player,msg -> send(PacketFlow.CLIENTBOUND,msg));
    }

    public synchronized void dropChunk(int dimension,int x,int z) {
        if (phase==Phase.PLAY) worldgen.stream.drop(dimension,x,z,msg -> send(PacketFlow.CLIENTBOUND,msg));
    }

    public void dig(EntityPlayer player,EnumSignal signal,int x,int y,int z,EnumFace face) {
        var intent = switch (signal) {
            case digging_block_start -> WorldgenActions.Intent.START;
            case digging_block_cancel -> WorldgenActions.Intent.CANCEL;
            case digging_block_complete -> WorldgenActions.Intent.FINISH;
            default -> throw new IllegalArgumentException("Invalid digging signal");
        };
        worldgen.stream.action(player,intent,new net.minecraft.core.BlockPos(x,y,z),
                intent==WorldgenActions.Intent.START ? face : null,false,msg -> send(PacketFlow.SERVERBOUND,msg));
    }

    public void useBlock(EntityPlayer player,RaycastCollision hit,boolean ctrl) {
        worldgen.stream.action(player,WorldgenActions.Intent.USE,
                new net.minecraft.core.BlockPos(hit.block_hit_x,hit.block_hit_y,hit.block_hit_z),
                hit.face_hit,ctrl,msg -> send(PacketFlow.SERVERBOUND,msg));
    }

    public void cancelDig() { worldgen.stream.actions.cancel(); }

    public synchronized void changedBlock(int dimension,int x,int y,int z) {
        if (phase==Phase.PLAY) worldgen.stream.changed(dimension,x,y,z);
    }

    public synchronized void changedBiomes(int dimension,int cx,int cz) {
        if (phase==Phase.PLAY) worldgen.stream.biomes(dimension,cx,cz);
    }

    private boolean collected;
    private Set<Identifier> configuration = Set.of();

    private static Identifier configKey(Identifier id) {
        return Identifier.fromNamespaceAndPath("fish_config", id.getNamespace() + "/" + id.getPath());
    }

    private static Map<Identifier,Channel> channels() {
        var all = new TreeMap<>(manifest(NetworkRegistry.play()));
        manifest(NetworkRegistry.configuration()).forEach((id, channel) -> all.put(configKey(id), channel));
        return all;
    }

    private void agree(Map<Identifier,Channel> remote) {
        Set<Identifier> common;
        try { common = negotiate(channels(), remote); }
        catch (IllegalArgumentException ex) {
            PayloadReport.failures.count("negotiation", 1);
            throw ex;
        }
        var config = new HashSet<Identifier>();
        for (var id : NetworkRegistry.configuration().keySet())
            if (common.contains(configKey(id))) config.add(id);
        configuration = Set.copyOf(config);
        var play = new HashSet<>(NetworkRegistry.play().keySet());
        play.retainAll(common);
        enabled = Set.copyOf(play);
    }

    public void loginFrame(byte[] bytes, Consumer<String> reject, NetHandler listener) throws IOException {
        if (phase == Phase.WAITING) {
            if (bytes != null) traffic.count("receivedFrameBytes", bytes.length);
            handshake(bytes, true);
        }
        else if (phase == Phase.AGREED) receive(bytes, PacketFlow.SERVERBOUND, null, reject, listener);
        else throw new IOException("Unexpected login payload");
    }

    public PayloadSession(INetworkManager network) {
        this.network = network;
        this.parts = new PayloadParts(network instanceof MemoryConnection);
    }

    public synchronized boolean begin(boolean supported) throws IOException {
        if (phase == Phase.WAITING || phase == Phase.CLOSING || phase == Phase.CLOSED) return false;
        if (phase == Phase.NEW && supported) {
            connectionType = ConnectionType.NEOFORGE;
            byte[] offer = hello(OFFER, channels());
            phase = Phase.WAITING;
            transmit(offer);
            return false;
        }
        if (phase == Phase.NEW) {
            connectionType = ConnectionType.VANILLA;
            agree(Map.of());
            phase = Phase.AGREED;
        }
        if (!collected) {
            collected = true;
            if (!(network instanceof MemoryConnection) && net.neoforged.fml.config.ModConfig.needsSync())
                tasks.add(settings.login());
            var event = new RegisterConfigurationTasksEvent(network);
            worldgen.configure(event,configuration,enabled);
            ModEvents.broadcast(() -> event);
            event.getConfigurationTasks().forEach(tasks::add);
        }
        try {
            if (!tasks.advance(System.nanoTime(), payload -> sendConfig(PacketFlow.CLIENTBOUND, payload))) return false;
        } catch (RuntimeException ex) {
            PayloadReport.failures.count("configuration", 1);
            throw ex;
        }
        if (settings.behind()) {
            tasks.add(settings.login());
            return false;
        }
        if (!outbound.isEmpty()) return false;
        activate();
        return true;
    }

    public synchronized void activate() {
        if (network instanceof MemoryConnection && phase == Phase.PLAY) return;
        if (phase == Phase.NEW) {
            // Direct activation has no layout acknowledgement. Extended saves must use MemoryLogin.
            if (network instanceof MemoryConnection && !org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout
                    .snapshot().dimensions().isEmpty())
                throw new IllegalStateException("Integrated worldgen layout was not negotiated");
            connectionType = (network instanceof MemoryConnection) ? ConnectionType.NEOFORGE : ConnectionType.VANILLA;
            agree(network instanceof MemoryConnection ? channels() : Map.of());
        } else if (phase != Phase.AGREED) throw new IllegalStateException("Unexpected payload login " + phase);
        phase = Phase.PLAY;
    }

    public synchronized void handshake(byte[] bytes, boolean server) throws IOException {
        if (phase != (server ? Phase.WAITING : Phase.NEW)) throw new IOException("Unexpected payload handshake");
        var remote = decode(bytes, server ? ACCEPT : OFFER, null, Set.of(), Map.of());
        agree(remote.manifest());
        connectionType = ConnectionType.NEOFORGE;
        phase = Phase.AGREED;
        if (!server) transmit(hello(ACCEPT, channels()));
    }

    private final PayloadParts parts;
    private final Queue<byte[]> outbound = new ArrayDeque<>();
    private int sequence, offset, queued;
    private final Queue<Work<?>> main = new ArrayDeque<>();
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64), Thread.ofVirtual().name("Fish payload worker").factory());

    private record Work<T>(Supplier<T> task, CompletableFuture<T> result) {
        void run() {
            if (result.isDone()) return;
            try { result.complete(task.get()); }
            catch (RuntimeException ex) { result.completeExceptionally(ex); }
        }
    }

    public boolean hasChannel(Identifier id) {
        return phase == Phase.PLAY ? enabled.contains(id) : phase == Phase.AGREED && configuration.contains(id);
    }

    // A terminal request must never compete for a slot in the bounded work queue.
    private Runnable termination;

    private boolean terminateIfRequested() {
        if (phase != Phase.CLOSING) return phase == Phase.CLOSED;
        Runnable action;
        synchronized (this) {
            action = termination;
            termination = null;
        }
        if (action != null) {
            try { close(); }
            finally { action.run(); }
        }
        return true;
    }

    public void close() {
        List<Work<?>> cancelled;
        synchronized (this) {
            if (phase == Phase.CLOSED) return;
            phase = Phase.CLOSED;
            termination = null;
            cancelled = List.copyOf(main);
            main.clear();
            tasks.clear();
            worldgen.clear();
            parts.clear();
            outbound.clear();
            queued = offset = sequence = 0;
            enabled = configuration = Set.of();
        }
        worker.shutdownNow();
        for (var work : cancelled) work.result.cancel(false);
        org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync.disconnect(network);
        net.neoforged.fml.config.ModConfig.disconnect(settings);
    }

    // Called from processReadPackets on the receiving game thread, including integrated play.
    public void tick() {
        if (terminateIfRequested()) return;
        if (phase != Phase.PLAY && phase != Phase.AGREED) return;
        long now = System.nanoTime();
        if (worldgen.stream.timedOut(now)) {
            network.networkShutdown("disconnect.genericReason", "Worldgen FULL acknowledgement timeout");
            return;
        }
        if (parts.expire(now)) {
            network.networkShutdown("disconnect.genericReason", "Payload fragment timeout");
            return;
        }
        if (phase == Phase.PLAY) settings.tick(this);
        for (int i = 0; i < 64; i++) {
            if (terminateIfRequested()) return;
            Work<?> work;
            synchronized (this) { work = main.poll(); }
            if (work == null) break;
            if (phase == Phase.PLAY || phase == Phase.AGREED) work.run();
            else work.result.cancel(false);
        }
        if (!terminateIfRequested()) flush();
    }

    private synchronized void flush() {
        // Pace large sends below the legacy TCP queue limit and preserve order with later packets.
        for (int i = 0; i < 4 && !outbound.isEmpty(); i++) {
            var data = outbound.element();
            if (data.length > MAX) {
                if (offset == 0) sequence++;
                transmit(PayloadParts.slice(data, sequence, offset));
                offset = PayloadParts.advance(offset);
                if (offset < data.length) continue;
            } else transmit(data);
            offset = 0;
            queued -= outbound.remove().length;
        }
    }

    private synchronized void submit(byte[] data, boolean snapshot) {
        if (phase != Phase.PLAY && phase != Phase.AGREED) throw new IllegalStateException("Closed payload session");
        if (data.length <= MAX && outbound.isEmpty()) transmit(data);
        else {
            // Data map snapshots retain their existing 8 MiB bound across all segments.
            int capacity = (snapshot || queued > 2 * PayloadParts.LIMIT) ? 10 : 2;
            if (queued + data.length > capacity * PayloadParts.LIMIT || outbound.size() >= 512)
                throw new IllegalStateException("Payload send queue full");
            outbound.add(data);
            queued += data.length;
        }
    }

    private void transmit(byte[] bytes) {
        network.addToSendQueue(new Packet250CustomPayload(CHANNEL, bytes));
        traffic.count("sentFrameBytes", bytes.length);
    }

    private synchronized void sendConfig(PacketFlow flow, CustomPacketPayload payload) {
        var id = payload.type().id();
        if (phase != Phase.AGREED || !configuration.contains(id))
            throw new IllegalStateException("Unavailable configuration payload " + id);
        sendConfigEntry(NetworkRegistry.configuration().get(id), flow, payload);
    }

    synchronized void sendConfigEntry(NetworkRegistry.Registration<?> entry, PacketFlow flow, CustomPacketPayload payload) {
        var id = payload.type().id();
        if (phase != Phase.AGREED || !configuration.contains(id))
            throw new IllegalStateException("Unavailable configuration payload " + id);
        check(entry, flow);
        try {
            submit(encode(entry, payload, flow, CONFIG, connectionType, registries(flow, true)), false);
            traffic.count("CONFIGURATION " + id + " sent", 1);
        }
        catch (IOException ex) { throw new UncheckedIOException("Configuration payload " + id, ex); }
    }

    public record Prepared(Identifier id, String owner, byte[] bytes, boolean immediate, boolean snapshot) {}

    public static Prepared prepare(PacketFlow flow, CustomPacketPayload payload) {
        var entry = NetworkRegistry.play().get(payload.type().id());
        return prepare(entry, flow, payload);
    }

    static Prepared prepare(NetworkRegistry.Registration<?> entry, PacketFlow flow, CustomPacketPayload payload) {
        return prepare(entry, flow, payload, registriesFor(flow, true));
    }

    static Prepared prepare(NetworkRegistry.Registration<?> entry, PacketFlow flow, CustomPacketPayload payload,
                            HolderLookup.Provider registries) {
        var id = payload.type().id();
        check(entry, flow);
        byte[] encoded;
        try {
            encoded = encode(entry, payload, flow, DATA, ConnectionType.NEOFORGE, registries);
        } catch (IOException ex) {
            PayloadReport.failures.count("encode", 1);
            throw new UncheckedIOException("Encoding " + id + " from " + entry.owner(), ex);
        } catch (RuntimeException ex) {
            PayloadReport.failures.count("send", 1);
            throw new IllegalStateException("Sending " + id + " from " + entry.owner(), ex);
        }
        boolean immediate = payload instanceof MenuSync.Open || payload instanceof WorldgenSync.Switch;
        boolean snapshot = payload instanceof BuiltinPayload && id.toString().equals(org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync.DATA);
        return new Prepared(id, entry.owner(), encoded, immediate, snapshot);
    }

    public void sendPrepared(Prepared prepared) {
        var id = prepared.id();
        if (phase != Phase.PLAY || !enabled.contains(id))
            throw new IllegalStateException("Payload unavailable " + id + " in " + phase);
        try {
            if (prepared.immediate()) transmit(prepared.bytes());
            else submit(prepared.bytes(), prepared.snapshot());
            traffic.count("PLAY " + id + " sent", 1);
        } catch (RuntimeException ex) {
            PayloadReport.failures.count("send", 1);
            throw new IllegalStateException("Sending " + id + " from " + prepared.owner(), ex);
        }
    }

    public void send(PacketFlow flow, CustomPacketPayload payload) {
        var id = payload.type().id();
        if (phase != Phase.PLAY || !enabled.contains(id))
            throw new IllegalStateException("Payload unavailable " + id + " in " + phase);
        var entry = NetworkRegistry.play().get(id);
        check(entry, flow);
        try {
            byte[] encoded = encode(entry, payload, flow, DATA, connectionType, registries(flow, true));
            if (payload instanceof MenuSync.Open || payload instanceof WorldgenSync.Switch) transmit(encoded);
            else submit(encoded, payload instanceof BuiltinPayload && id.toString().equals(org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync.DATA));
            traffic.count("PLAY " + id + " sent", 1);
        } catch (IOException ex) {
            PayloadReport.failures.count("encode", 1);
            throw new UncheckedIOException("Encoding " + id + " from " + entry.owner(), ex);
        } catch (RuntimeException ex) {
            PayloadReport.failures.count("send", 1);
            throw new IllegalStateException("Sending " + id + " from " + entry.owner(), ex);
        }
    }

    public void receive(byte[] bytes, PacketFlow flow, EntityPlayer player, Consumer<String> disconnect) {
        receive(bytes, flow, player, disconnect, null);
    }

    public void receive(byte[] bytes, PacketFlow flow, EntityPlayer player, Consumer<String> disconnect, NetHandler listener) {
        if (terminateIfRequested()) return;
        try {
            if (bytes != null) traffic.count("receivedFrameBytes", bytes.length);
            if (phase == Phase.NEW && flow.isClientbound()) {
                handshake(bytes, false);
                return;
            }
            boolean config = phase == Phase.AGREED;
            if (!config && (phase != Phase.PLAY || player == null)) throw new IOException("Unexpected payload in " + phase);
            var data = parts.accept(bytes, flow, System.nanoTime());
            if (data == null) return;
            var table = config ? NetworkRegistry.configuration() : NetworkRegistry.play();
            var payload = decode(data, config ? CONFIG : DATA, flow, config ? configuration : enabled, table,
                    connectionType, registries(flow, false)).payload();
            var entry = table.get(payload.type().id());
            traffic.count((config ? "CONFIGURATION " : "PLAY ") + entry.type().id() + " received", 1);
            var context = new Context(player, flow, disconnect, Thread.currentThread(), listener);
            var policy = flow.isClientbound() ? entry.clientThread() : entry.serverThread();
            Runnable invoke = () -> {
                if (phase != context.stage) return;
                try {
                    dispatch(payload, context, entry);
                } catch (RuntimeException ex) {
                    PayloadReport.failures.count("handler", 1);
                    String reason = "Payload " + entry.type().id() + " from " + entry.owner() + " failed";
                    System.getLogger("FishPayload").log(System.Logger.Level.ERROR, reason, ex);
                    context.disconnect(reason);
                }
            };
            if (policy == HandlerThread.NETWORK) worker.execute(invoke);
            else invoke.run();
        } catch (IOException | RuntimeException ex) {
            PayloadReport.failures.count("receive", 1);
            close();
            System.getLogger("FishPayload").log(System.Logger.Level.WARNING, "Rejected " + flow + " payload", ex);
            disconnect.accept("Fish payload: " + ex.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends CustomPacketPayload> void dispatch(T payload, IPayloadContext context, NetworkRegistry.Registration<?> registration) {
        var entry = (NetworkRegistry.Registration<T>) registration;
        var handler = context.flow().isClientbound() ? entry.client() : entry.server();
        if (handler == null)
            throw new IllegalStateException("No " + context.flow() + " handler for " + entry.type().id());
        handler.handle(payload, context);
    }

    final class Context implements IPayloadContext {
        WorldgenSync worldgen() { return worldgen; }
        ConfigSync settings() { return settings; }
        private final EntityPlayer player;
        private final PacketFlow flow;
        private final Consumer<String> disconnect;
        private final Thread owner;
        private final Phase stage = phase;

        private final NetHandler listener;
        public NetHandler listener() { return Objects.requireNonNull(listener, "No packet listener"); }
        public INetworkManager connection() { return network; }
        public ConnectionType connectionType() { return PayloadSession.this.connectionType; }
        public boolean hasChannel(Identifier id) { return PayloadSession.this.hasChannel(id); }

        public void handle(CustomPacketPayload payload) {
            handle(payload, stage == Phase.PLAY ? NetworkRegistry.play() : NetworkRegistry.configuration());
        }

        void handle(CustomPacketPayload payload, Map<Identifier, NetworkRegistry.Registration<?>> table) {
            Objects.requireNonNull(payload, "payload");
            if (phase != stage) throw new IllegalStateException("Inactive payload context");
            var entry = table.get(payload.type().id());
            check(entry, flow);
            if (!entry.type().equals(payload.type()))
                throw new IllegalArgumentException("Payload type mismatch " + payload.type().id());
            var handler = flow.isClientbound() ? entry.client() : entry.server();
            if (handler == null)
                throw new IllegalStateException("No " + flow + " handler for " + entry.type().id());
            var policy = flow.isClientbound() ? entry.clientThread() : entry.serverThread();
            Runnable invoke = () -> {
                if (phase != stage) return;
                try {
                    dispatch(payload, this, entry);
                } catch (RuntimeException ex) {
                    PayloadReport.failures.count("handler", 1);
                    String reason = "Payload " + entry.type().id() + " from " + entry.owner() + " failed";
                    System.getLogger("FishPayload").log(System.Logger.Level.ERROR, reason, ex);
                    disconnect(reason);
                }
            };
            if (policy == HandlerThread.MAIN) {
                if (Thread.currentThread() == owner) dispatch(payload, this, entry);
                else enqueueWork(invoke);
            } else {
                if (Thread.currentThread() == owner) worker.execute(invoke);
                else dispatch(payload, this, entry);
            }
        }

        Context(EntityPlayer player, PacketFlow flow, Consumer<String> disconnect, Thread owner, NetHandler listener) {
            this.listener = listener;
            this.player = player;
            this.flow = flow;
            this.disconnect = disconnect;
            this.owner = owner;
        }

        public EntityPlayer player() {
            if (stage != Phase.PLAY) throw new UnsupportedOperationException("No player during configuration");
            return player;
        }
        public void finishCurrentTask(net.minecraft.server.network.ConfigurationTask.Type type) {
            if (stage != Phase.AGREED || phase != stage || !flow.isServerbound() || Thread.currentThread() != owner)
                throw new UnsupportedOperationException("Finish on the configuring server thread");
            tasks.finish(type);
        }
        public PacketFlow flow() { return flow; }
        public ConnectionProtocol protocol() { return stage == Phase.PLAY ? ConnectionProtocol.PLAY : ConnectionProtocol.CONFIGURATION; }
        public void reply(CustomPacketPayload payload) {
            var reverse = flow.isClientbound() ? PacketFlow.SERVERBOUND : PacketFlow.CLIENTBOUND;
            if (stage == Phase.AGREED) sendConfig(reverse, payload);
            else send(reverse, payload);
        }
        public void disconnect(String reason) {
            synchronized (PayloadSession.this) {
                if (phase != stage || phase == Phase.CLOSING || phase == Phase.CLOSED) return;
                termination = () -> disconnect.accept(reason);
                phase = Phase.CLOSING;
            }
            if (Thread.currentThread() == owner) terminateIfRequested();
        }
        public CompletableFuture<Void> enqueueWork(Runnable task) {
            return enqueueWork(() -> { task.run(); return null; });
        }
        public <T> CompletableFuture<T> enqueueWork(Supplier<T> task) {
            Objects.requireNonNull(task);
            var work = new Work<>(() -> {
                if (phase != stage) throw new CancellationException("Payload phase ended");
                return task.get();
            }, new CompletableFuture<T>());
            synchronized (PayloadSession.this) {
                if (phase != stage || phase == Phase.CLOSED)
                    return CompletableFuture.failedFuture(new IllegalStateException("Inactive payload context"));
                if (Thread.currentThread() != owner) {
                    if (main.size() >= 256)
                        return CompletableFuture.failedFuture(new RejectedExecutionException("Payload task queue full"));
                    main.add(work);
                    return work.result;
                }
            }
            work.run();
            return work.result;
        }
    }
}
