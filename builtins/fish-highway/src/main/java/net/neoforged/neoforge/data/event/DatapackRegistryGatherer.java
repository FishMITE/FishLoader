package net.neoforged.neoforge.data.event;

import com.mojang.serialization.Codec;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.ICondition;

public interface DatapackRegistryGatherer {
    <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap);

    <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, Codec<T> codec, Consumer<BootstrapContext<T>> bootstrap);

    DatapackRegistryGatherer withConditions(ResourceKey<?> entryKey, ICondition... conditions);

    DatapackRegistryGatherer gatherFor(String modId, String... moreModIds);
}
