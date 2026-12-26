package net.neoforged.neoforge.registries;

import java.util.function.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class RegisterEvent extends Event implements IModBusEvent {
    private final Registry<?> registry;

    public RegisterEvent(Registry<?> registry) { this.registry = registry; }
    public Registry<?> getRegistry() { return registry; }
    @SuppressWarnings("unchecked")
    public <T> Registry<T> getRegistry(ResourceKey<? extends Registry<T>> key) {
        return key.equals(registry.key()) ? (Registry<T>) registry : null;
    }

    public ResourceKey<? extends Registry<?>> getRegistryKey() { return registry.key(); }

    public <T> void register(ResourceKey<? extends Registry<T>> key, Identifier name, Supplier<T> value) {
        register(key, helper -> helper.register(name, value.get()));
    }

    @SuppressWarnings("unchecked")
    public <T> void register(ResourceKey<? extends Registry<T>> key, Consumer<RegisterHelper<T>> action) {
        if (key.equals(registry.key()))
            action.accept((name, value) -> Registry.register((Registry<T>) registry, name, value));
    }

    public interface RegisterHelper<T> {
        void register(Identifier name, T value);
    }
}
