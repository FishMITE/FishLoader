package net.neoforged.neoforge.network.registration;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import java.util.Objects;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;

/** PLAY registrations are published only after both registration passes succeed. */
public final class NetworkRegistry {
    public enum Direction { SERVERBOUND, CLIENTBOUND, BOTH }

    public record Registration<T extends CustomPacketPayload>(
            String owner, CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            String version, boolean optional, Direction direction, HandlerThread serverThread, IPayloadHandler<T> server,
            HandlerThread clientThread, IPayloadHandler<T> client, boolean largeClientbound) {}

    private static volatile Map<Identifier, Registration<?>> play;
    private final Map<Identifier, Registration<?>> entries = new TreeMap<>();
    private final Map<Identifier, Registration<?>> config = new TreeMap<>();
    private static volatile Map<Identifier, Registration<?>> configuration;
    private Scope active;

    public static Map<Identifier, Registration<?>> configuration() {
        return Objects.requireNonNull(configuration, "Payload registration incomplete");
    }

    NetworkRegistry() {}

    public static Map<Identifier, Registration<?>> play() {
        return Objects.requireNonNull(play, "Payload registration incomplete");
    }

    public static boolean hasChannel(net.minecraft.INetworkManager network, Identifier id) {
        return network instanceof PayloadSession.Access access && access.highway$payloads().hasChannel(id);
    }

    public static boolean hasChannel(net.minecraft.INetworkManager network, CustomPacketPayload.Type<?> type) {
        return hasChannel(network, type.id());
    }

    public static boolean hasChannel(net.minecraft.NetHandler listener, Identifier id) {
        return listener != null && hasChannel(listener.getNetManager(), id);
    }

    public static boolean hasChannel(net.minecraft.NetHandler listener, CustomPacketPayload.Type<?> type) {
        return hasChannel(listener, type.id());
    }

    public static boolean hasChannel(net.minecraft.ServerPlayer player, Identifier id) {
        return player != null && player.playerNetServerHandler != null
                && hasChannel(player.playerNetServerHandler.getNetManager(), id);
    }

    public static boolean hasChannel(net.minecraft.ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return hasChannel(player, type.id());
    }

    public static ConnectionType connectionType(net.minecraft.INetworkManager network) {
        return network instanceof PayloadSession.Access access
                ? access.highway$payloads().connectionType()
                : ConnectionType.VANILLA;
    }

    public static ConnectionType connectionType(net.minecraft.NetHandler listener) {
        return listener != null ? connectionType(listener.getNetManager()) : ConnectionType.VANILLA;
    }

    public static ConnectionType connectionType(net.minecraft.ServerPlayer player) {
        return player != null && player.playerNetServerHandler != null
                ? connectionType(player.playerNetServerHandler.getNetManager())
                : ConnectionType.VANILLA;
    }

    public static synchronized void init(boolean client) {
        if (play != null) throw new IllegalStateException("Payload registry frozen");
        var registry = new NetworkRegistry();
        try {
            org.moddedmite.fishloader.builtin.highway.game.network.BuiltinPayload.register(
                    new PayloadRegistrar(registry.open("fish-highway", false), "1"));
            ModEvents.broadcastWithOwner(id -> new RegisterPayloadHandlersEvent(registry.open(id, false)));
            if (client) ClientPass.run(registry);
            var frozen = registry.freeze(client);
            configuration = Collections.unmodifiableMap(new TreeMap<>(registry.config));
            play = frozen;
        } finally {
            registry.active = null;
        }
    }

    private static final class ClientPass {
        static void run(NetworkRegistry registry) {
            ModEvents.broadcastWithOwner(id ->
                    new net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent(registry.open(id, true)));
        }
    }

    Scope open(String owner, boolean client) { return active = new Scope(owner, client); }

    Map<Identifier, Registration<?>> freeze(boolean client) {
        active = null;
        if (client) for (var table : java.util.List.of(entries, config)) table.forEach((id, entry) -> {
            if (entry.direction != Direction.SERVERBOUND && entry.client == null)
                throw new IllegalStateException("Missing client handler for " + id + " from " + entry.owner);
        });
        return Collections.unmodifiableMap(new TreeMap<>(entries));
    }

    public final class Scope {
        private final String owner;
        private final boolean client;
        private final Thread thread = Thread.currentThread();

        private Scope(String owner, boolean client) {
            this.owner = owner;
            this.client = client;
        }

        private void check(boolean binding) {
            if (thread != Thread.currentThread() || active != this || client != binding)
                throw new IllegalStateException("Outside payload registration for " + owner);
        }

        <T extends CustomPacketPayload> void addConfiguration(boolean common, CustomPacketPayload.Type<T> type,
                StreamCodec<? super net.minecraft.network.FriendlyByteBuf, T> codec, String version, boolean optional,
                HandlerThread policy, boolean large, Direction direction, IPayloadHandler<T> server, IPayloadHandler<T> receiver) {
            check(false);
            var id = type.id();
            validate(config, id);
            if (common) validate(entries, id);
            Objects.requireNonNull(codec);
            // Present only a stream view before the registry layout has been exchanged.
            StreamCodec<RegistryFriendlyByteBuf, T> plain = StreamCodec.ofChecked(
                    (buf, value) -> codec.encode(new net.minecraft.network.FriendlyByteBuf(buf.output()), value),
                    buf -> codec.decode(new net.minecraft.network.FriendlyByteBuf(buf.input())));
            if (common) add(type, codec, version, optional, policy, large, direction, server, receiver);
            config.put(id, new Registration<>(owner, type, plain, version, optional, direction, policy, server,
                    policy, receiver, false));
        }

        private void validate(Map<Identifier, Registration<?>> table, Identifier id) {
            if ("minecraft".equals(id.getNamespace()) || "fish_config".equals(id.getNamespace()))
                throw new IllegalArgumentException("Reserved payload " + id);
            var previous = table.get(id);
            if (previous != null)
                throw new IllegalArgumentException("Duplicate payload " + id + " from " + previous.owner + " and " + owner);
        }

        <T extends CustomPacketPayload> void add(CustomPacketPayload.Type<T> type,
                StreamCodec<? super RegistryFriendlyByteBuf, T> codec, String version, boolean optional,
                HandlerThread policy, boolean large, Direction direction, IPayloadHandler<T> server, IPayloadHandler<T> receiver) {
            check(false);
            var id = type.id();
            validate(entries, id);
            entries.put(id, new Registration<>(owner, type, Objects.requireNonNull(codec),
                    version, optional, direction, policy, server, policy, receiver, large && direction != Direction.SERVERBOUND));
        }

        @SuppressWarnings("unchecked")
        public <T extends CustomPacketPayload> void bind(CustomPacketPayload.Type<T> type, HandlerThread policy,
                                                        IPayloadHandler<T> handler) {
            check(true);
            var targets = java.util.List.of(entries, config).stream().filter(table -> {
                var r = table.get(type.id());
                return r != null && r.client == null && r.direction != Direction.SERVERBOUND && owner.equals(r.owner);
            }).toList();
            if (targets.isEmpty())
                throw new IllegalArgumentException("Invalid client binding for " + type.id() + " by " + owner);
            for (var table : targets) {
                var entry = (Registration<T>) table.get(type.id());
                table.put(type.id(), new Registration<>(owner, type, entry.codec, entry.version, entry.optional,
                        entry.direction, entry.serverThread, entry.server, Objects.requireNonNull(policy),
                        Objects.requireNonNull(handler), entry.largeClientbound));
            }
        }
    }
}
