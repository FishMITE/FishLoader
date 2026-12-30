package net.neoforged.neoforge.resource;

import net.minecraft.resources.Identifier;

public final class NeoForgeReloadListeners {
    public static final Identifier DATA_MAPS = Identifier.parse("neoforge:data_maps");
    public static final ListenerKey<net.neoforged.neoforge.registries.DataMapLoader> DATA_MAPS_KEY = ListenerKey.create(DATA_MAPS);
    private NeoForgeReloadListeners() {}
}
