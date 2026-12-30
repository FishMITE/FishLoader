package net.neoforged.neoforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.holdersets.HolderSetType;

public final class NeoForgeRegistries {
    public static final Registry<HolderSetType> HOLDER_SET_TYPES = new BaseMappedRegistry<>(
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:holder_set_type")));
}
