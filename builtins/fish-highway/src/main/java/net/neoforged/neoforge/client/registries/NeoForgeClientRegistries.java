package net.neoforged.neoforge.client.registries;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.client.event.ModelEvent;

public final class NeoForgeClientRegistries {
    public static final class Keys {
        public static final ResourceKey<Registry<ModelEvent.Loader>> UNBAKED_MODEL_LOADER =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:unbaked_model_loader"));
    }
    public static final Registry<ModelEvent.Loader> UNBAKED_MODEL_LOADER = new MappedRegistry<>(Keys.UNBAKED_MODEL_LOADER);
}
