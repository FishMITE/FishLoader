package net.neoforged.neoforge.registries.datamaps.builtin;

import net.minecraft.Block;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

public final class NeoForgeDataMaps {
    private NeoForgeDataMaps() {}
    public static final DataMapType<Block, Flammable> FLAMMABLE = DataMapType.builder(
            Identifier.parse("neoforge:flammable"), Registries.BLOCK, Flammable.CODEC).synced(Flammable.CODEC, false).build();
}
