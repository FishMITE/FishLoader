package net.minecraft.commands;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

public interface CommandBuildContext {
    HolderLookup.Provider registries();

    default <T> Optional<Registry<T>> lookup(ResourceKey<? extends Registry<T>> key) {
        return this.registries().lookupRegistry(key);
    }

    default <T> Registry<T> lookupOrThrow(ResourceKey<? extends Registry<T>> key) {
        return this.registries().registryOrThrow(key);
    }

    static CommandBuildContext simple(HolderLookup.Provider registries) {
        return () -> registries;
    }

    static CommandBuildContext builtin() {
        return simple(HolderLookup.Provider.builtins());
    }
}
