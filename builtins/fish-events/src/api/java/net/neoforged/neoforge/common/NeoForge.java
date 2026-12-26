package net.neoforged.neoforge.common;

import net.neoforged.bus.api.*;
import net.neoforged.fml.event.IModBusEvent;

public final class NeoForge {
    private NeoForge() {}

    public static final IEventBus EVENT_BUS = BusBuilder.builder().checkTypesOnDispatch().classChecker(type -> {
        if (IModBusEvent.class.isAssignableFrom(type))
            throw new IllegalArgumentException("Use the owning mod bus for " + type);
    }).build();
}
