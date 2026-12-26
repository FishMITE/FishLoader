package net.neoforged.neoforge.registries;

import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

public interface IRegistryExtension<R> {
    default <T> Map<ResourceKey<R>, T> getDataMap(DataMapType<R, T> type) { return Map.of(); }
}
