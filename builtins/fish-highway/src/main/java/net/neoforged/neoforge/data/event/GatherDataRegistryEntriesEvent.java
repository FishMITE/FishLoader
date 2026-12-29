package net.neoforged.neoforge.data.event;

import com.mojang.serialization.Codec;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.ICondition;

public final class GatherDataRegistryEntriesEvent extends net.neoforged.bus.api.Event
        implements net.neoforged.fml.event.IModBusEvent, DatapackRegistryGatherer {
    private final String modId;
    private final DatapackRegistryGatherer delegate;

    public GatherDataRegistryEntriesEvent(String modId, DatapackRegistryGatherer delegate) {
        this.modId = modId;
        this.delegate = delegate;
    }

    public String getModId() {
        return modId;
    }

    @Override
    public <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap) {
        return delegate.add(key, bootstrap);
    }

    @Override
    public <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, Codec<T> codec, Consumer<BootstrapContext<T>> bootstrap) {
        return delegate.add(key, codec, bootstrap);
    }

    @Override
    public DatapackRegistryGatherer withConditions(ResourceKey<?> entryKey, ICondition... conditions) {
        return delegate.withConditions(entryKey, conditions);
    }

    @Override
    public DatapackRegistryGatherer gatherFor(String modId, String... moreModIds) {
        return delegate.gatherFor(modId, moreModIds);
    }
}
