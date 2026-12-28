package net.neoforged.neoforge.registries;

import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public final class RegistryManager {
    private RegistryManager() {}

    /** Current connection's registry view, or the local startup registries when disconnected. */
    public static net.minecraft.core.HolderLookup.Provider clientRegistries() {
        return org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.clientRegistries();
    }

    @SuppressWarnings("unchecked")
    public static <R> DataMapType<R, ?> getDataMap(ResourceKey<? extends Registry<R>> registry, Identifier id) {
        return (DataMapType<R, ?>) getDataMaps().getOrDefault(registry, Map.of()).get(id);
    }

    public static Map<ResourceKey<Registry<?>>, Map<Identifier, DataMapType<?, ?>>> getDataMaps() {
        return RegistryBootstrap.dataMaps();
    }
}
