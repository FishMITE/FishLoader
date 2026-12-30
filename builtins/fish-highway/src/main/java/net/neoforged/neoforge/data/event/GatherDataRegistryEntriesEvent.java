package net.neoforged.neoforge.data.event;

import net.neoforged.fml.ModContainer;
import net.minecraft.core.registries.MultiRegistryBootstrap;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

public final class GatherDataRegistryEntriesEvent extends net.neoforged.bus.api.Event
        implements net.neoforged.fml.event.IModBusEvent, GlobalDatapackRegistryGatherer {
    private final ModContainer modContainer;
    private final GlobalDatapackRegistryGatherer delegate;

    public GatherDataRegistryEntriesEvent(ModContainer modContainer, GlobalDatapackRegistryGatherer delegate) {
        this.modContainer = modContainer;
        this.delegate = delegate;
    }

    public ModContainer getModContainer() {
        return modContainer;
    }

    @Override
    public <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, SingleRegistryBootstrap<T> bootstrap) {
        return delegate.add(key, bootstrap);
    }

    @Override
    public DatapackRegistryGatherer add(MultiRegistryBootstrap bootstrap) {
        return delegate.add(bootstrap);
    }

    @Override
    public DatapackRegistryGatherer gatherFor(String modId, String... moreModIds) {
        return delegate.gatherFor(modId, moreModIds);
    }
}
