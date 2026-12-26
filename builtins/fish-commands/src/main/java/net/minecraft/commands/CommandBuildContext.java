package net.minecraft.commands;

import net.minecraft.core.HolderLookup;

public interface CommandBuildContext {
    HolderLookup.Provider registries();

    static CommandBuildContext simple(HolderLookup.Provider registries) {
        return () -> registries;
    }

    static CommandBuildContext builtin() {
        return simple(HolderLookup.Provider.builtins());
    }
}
