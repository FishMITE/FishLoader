package net.minecraft.server.packs;

import java.io.InputStream;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.resources.IoSupplier;

public interface PackResources extends AutoCloseable, net.neoforged.neoforge.common.extensions.PackMetadataResourcesExtension {
    String METADATA_EXTENSION = ".mcmeta";
    String PACK_META = "pack.mcmeta";

    IoSupplier<InputStream> getResource(PackType type, Identifier location);

    void listResources(PackType type, String namespace, String directory, PackResources.ResourceOutput output);

    Set<String> getNamespaces(PackType type);

    IoSupplier<InputStream> getRootResource(String... path);
    <T> T getMetadataSection(net.minecraft.server.packs.metadata.MetadataSectionType<T> section) throws java.io.IOException;
    @Override void close();
    String packId();

    Optional<KnownPack> knownPackInfo();

    @FunctionalInterface
    interface Filter {
        boolean isFiltered(Identifier resourceId);
    }

    @FunctionalInterface
    interface ResourceOutput extends BiConsumer<Identifier, IoSupplier<InputStream>> {
    }
}
