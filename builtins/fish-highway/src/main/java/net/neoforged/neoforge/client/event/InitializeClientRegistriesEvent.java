package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/** Initialize custom client registries after all registry entries have been published. */
public final class InitializeClientRegistriesEvent extends Event implements IModBusEvent {
    public InitializeClientRegistriesEvent() {}
}
