package net.neoforged.neoforge.registries;

import net.minecraft.core.Registry;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public final class NewRegistryEvent extends Event implements IModBusEvent {
    public <T> Registry<T> create(RegistryBuilder<T> builder) {
        var registry = builder.create();
        register(registry);
        return registry;
    }

    public <T> void register(Registry<T> registry) {
        RegistryBootstrap.addRegistry(registry);
    }
}
