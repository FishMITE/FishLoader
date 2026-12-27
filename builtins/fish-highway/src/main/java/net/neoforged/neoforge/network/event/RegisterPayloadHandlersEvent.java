package net.neoforged.neoforge.network.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.network.registration.*;

public final class RegisterPayloadHandlersEvent extends Event implements IModBusEvent {
    private final NetworkRegistry.Scope scope;

    public RegisterPayloadHandlersEvent(NetworkRegistry.Scope scope) { this.scope = scope; }

    public PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar(scope, version);
    }
}
