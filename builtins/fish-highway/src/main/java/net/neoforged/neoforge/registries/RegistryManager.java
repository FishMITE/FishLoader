package net.neoforged.neoforge.registries;

import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.moddedmite.fishloader.builtin.highway.game.RegistryBootstrap;

public final class RegistryManager {
    private RegistryManager() {}

    @SuppressWarnings("unchecked")
    public static <R> DataMapType<R, ?> getDataMap(ResourceKey<? extends Registry<R>> registry, Identifier id) {
        return (DataMapType<R, ?>) getDataMaps().getOrDefault(registry, Map.of()).get(id);
    }

    public static Map<ResourceKey<Registry<?>>, Map<Identifier, DataMapType<?, ?>>> getDataMaps() {
        return RegistryBootstrap.dataMaps();
    }
}
