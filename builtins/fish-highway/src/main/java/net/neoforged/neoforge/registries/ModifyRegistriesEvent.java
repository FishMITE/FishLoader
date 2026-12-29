package net.neoforged.neoforge.registries;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/** After static registry creation and before dispatching the first RegisterEvent. */
public final class ModifyRegistriesEvent extends Event implements IModBusEvent {
    private final List<Registry<?>> registries;
    private final HolderLookup.Provider lookup;

    public ModifyRegistriesEvent(List<Registry<?>> registries, HolderLookup.Provider lookup) {
        this.registries = List.copyOf(registries);
        this.lookup = lookup;
    }

    public Iterable<? extends Registry<?>> getRegistries() { return registries; }
    public <T> Registry<T> getRegistry(ResourceKey<? extends Registry<T>> key) {
        return lookup.registryOrThrow(key);
    }
}
