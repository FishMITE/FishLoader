package net.minecraft.server.packs;

import java.io.InputStream;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.IoSupplier;

public interface PackResources extends PackMetadataResources {
    String METADATA_EXTENSION = ".mcmeta";
    String PACK_META = "pack.mcmeta";

    IoSupplier<InputStream> getResource(PackType type, Identifier location);

    void listResources(PackType type, String namespace, String directory, PackResources.ResourceOutput output);

    Set<String> getNamespaces(PackType type);

    @FunctionalInterface
    interface Filter {
        boolean isFiltered(Identifier resourceId);
    }

    @FunctionalInterface
    interface ResourceOutput extends BiConsumer<Identifier, IoSupplier<InputStream>> {
    }
}
