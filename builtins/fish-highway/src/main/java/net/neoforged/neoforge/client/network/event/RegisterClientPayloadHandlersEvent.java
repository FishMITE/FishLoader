package net.neoforged.neoforge.client.network.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.network.registration.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

public final class RegisterClientPayloadHandlersEvent extends Event implements IModBusEvent {
    private final NetworkRegistry.Scope scope;

    public RegisterClientPayloadHandlersEvent(NetworkRegistry.Scope scope) { this.scope = scope; }

    public <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, IPayloadHandler<T> handler) {
        register(type, HandlerThread.MAIN, handler);
    }

    public <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, HandlerThread thread,
                                                        IPayloadHandler<T> handler) {
        scope.bind(type, thread, handler);
    }
}
