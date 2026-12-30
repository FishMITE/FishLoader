package net.neoforged.neoforge.network.registration;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import java.util.Objects;

public final class PayloadRegistrar {
    private final NetworkRegistry.Scope scope;
    private final String version;
    private final boolean optional;
    private final HandlerThread thread;
    private final boolean large;

    public PayloadRegistrar(NetworkRegistry.Scope scope, String version) {
        this(scope, version, false, HandlerThread.MAIN, false);
    }

    private PayloadRegistrar(NetworkRegistry.Scope scope, String version, boolean optional, HandlerThread thread, boolean large) {
        this.large = large;
        this.scope = Objects.requireNonNull(scope);
        this.version = version.strip();
        if (this.version.isEmpty()) throw new IllegalArgumentException("Blank payload version");
        this.optional = optional;
        this.thread = Objects.requireNonNull(thread);
    }

    /** Allow fragmented clientbound messages up to 1 MiB for subsequent registrations. */
    public PayloadRegistrar largeClientbound() { return new PayloadRegistrar(scope, version, optional, thread, true); }

    public PayloadRegistrar optional() { return new PayloadRegistrar(scope, version, true, thread, large); }
    public PayloadRegistrar versioned(String value) { return new PayloadRegistrar(scope, value, optional, thread, large); }
    public PayloadRegistrar executesOn(HandlerThread value) { return new PayloadRegistrar(scope, version, optional, value, large); }

    public <T extends CustomPacketPayload> PayloadRegistrar playToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> server) {
        scope.add(type, codec, version, optional, thread, large, NetworkRegistry.Direction.SERVERBOUND,
                Objects.requireNonNull(server), null);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        scope.add(type, codec, version, optional, thread, large, NetworkRegistry.Direction.CLIENTBOUND,
                null, null);
        return this;
    }

    /** @deprecated Register client handlers via {@code RegisterClientPayloadHandlersEvent#register} for side safety. */
    @Deprecated
    public <T extends CustomPacketPayload> PayloadRegistrar playToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> client) {
        scope.add(type, codec, version, optional, thread, large, NetworkRegistry.Direction.CLIENTBOUND,
                null, Objects.requireNonNull(client));
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> server) {
        scope.add(type, codec, version, optional, thread, large, NetworkRegistry.Direction.BOTH,
                Objects.requireNonNull(server), null);
        return this;
    }

    /** @deprecated Register client handlers via {@code RegisterClientPayloadHandlersEvent#register} for side safety. */
    @Deprecated
    public <T extends CustomPacketPayload> PayloadRegistrar playBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> server, IPayloadHandler<T> client) {
        scope.add(type, codec, version, optional, thread, large, NetworkRegistry.Direction.BOTH,
                Objects.requireNonNull(server), client);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar configurationToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> server) {
        scope.addConfiguration(false, type, codec, version, optional, thread, large, NetworkRegistry.Direction.SERVERBOUND,
                Objects.requireNonNull(server), null);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar configurationToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec) {
        scope.addConfiguration(false, type, codec, version, optional, thread, large, NetworkRegistry.Direction.CLIENTBOUND,
                null, null);
        return this;
    }

    /** @deprecated Register client handlers via {@code RegisterClientPayloadHandlersEvent#register} for side safety. */
    @Deprecated
    public <T extends CustomPacketPayload> PayloadRegistrar configurationToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> client) {
        scope.addConfiguration(false, type, codec, version, optional, thread, large, NetworkRegistry.Direction.CLIENTBOUND,
                null, Objects.requireNonNull(client));
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar configurationBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> server) {
        scope.addConfiguration(false, type, codec, version, optional, thread, large, NetworkRegistry.Direction.BOTH,
                Objects.requireNonNull(server), null);
        return this;
    }

    /** @deprecated Register client handlers via {@code RegisterClientPayloadHandlersEvent#register} for side safety. */
    @Deprecated
    public <T extends CustomPacketPayload> PayloadRegistrar configurationBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> server, IPayloadHandler<T> client) {
        scope.addConfiguration(false, type, codec, version, optional, thread, large, NetworkRegistry.Direction.BOTH,
                Objects.requireNonNull(server), client);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar commonToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> server) {
        scope.addConfiguration(true, type, codec, version, optional, thread, large, NetworkRegistry.Direction.SERVERBOUND,
                Objects.requireNonNull(server), null);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar commonToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec) {
        scope.addConfiguration(true, type, codec, version, optional, thread, large, NetworkRegistry.Direction.CLIENTBOUND,
                null, null);
        return this;
    }

    /** @deprecated Register client handlers via {@code RegisterClientPayloadHandlersEvent#register} for side safety. */
    @Deprecated
    public <T extends CustomPacketPayload> PayloadRegistrar commonToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> client) {
        scope.addConfiguration(true, type, codec, version, optional, thread, large, NetworkRegistry.Direction.CLIENTBOUND,
                null, Objects.requireNonNull(client));
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar commonBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> server) {
        scope.addConfiguration(true, type, codec, version, optional, thread, large, NetworkRegistry.Direction.BOTH,
                Objects.requireNonNull(server), null);
        return this;
    }

    /** @deprecated Register client handlers via {@code RegisterClientPayloadHandlersEvent#register} for side safety. */
    @Deprecated
    public <T extends CustomPacketPayload> PayloadRegistrar commonBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> server, IPayloadHandler<T> client) {
        scope.addConfiguration(true, type, codec, version, optional, thread, large, NetworkRegistry.Direction.BOTH,
                Objects.requireNonNull(server), client);
        return this;
    }
}
