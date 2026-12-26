package net.neoforged.neoforge.registries.datamaps;

import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.Event;

/** Fired on the game bus once per participating registry after the complete batch is visible. */
public final class DataMapsUpdatedEvent extends Event {
    public enum UpdateCause {
        SERVER_RELOAD, CLIENT_SYNC, CLIENT_DEFAULT;
        public boolean isClient() { return this != SERVER_RELOAD; }
    }

    private final HolderLookup.Provider registries;
    private final Registry<?> registry;
    private final UpdateCause cause;

    public DataMapsUpdatedEvent(HolderLookup.Provider registries, Registry<?> registry, UpdateCause cause) {
        this.registries = registries;
        this.registry = registry;
        this.cause = cause;
    }

    public HolderLookup.Provider getRegistries() { return registries; }
    public Registry<?> getRegistry() { return registry; }
    public ResourceKey<? extends Registry<?>> getRegistryKey() { return registry.key(); }
    public UpdateCause getCause() { return cause; }

    public <T> void ifRegistry(ResourceKey<Registry<T>> key, Consumer<Registry<T>> action) {
        if (key.equals(registry.key())) action.accept(registries.registryOrThrow(key));
    }
}
