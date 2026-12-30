package net.minecraft.server;

import java.util.List;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;

public enum RegistryLayer {
    STATIC,
    WORLD,
    DIMENSIONS,
    RELOADABLE;

    private static final List<RegistryLayer> VALUES = List.of(values());

    public static LayeredRegistryAccess<RegistryLayer> createRegistryAccess() {
        var tables = HolderLookup.Provider.builtins().listRegistries().map(r -> (Registry<?>) r).toList();
        return new LayeredRegistryAccess<>(VALUES).replaceFrom(STATIC, new RegistryAccess.ImmutableRegistryAccess(tables).freeze());
    }
}
