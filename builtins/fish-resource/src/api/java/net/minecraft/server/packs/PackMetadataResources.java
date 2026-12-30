package net.minecraft.server.packs;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;

import net.neoforged.neoforge.common.extensions.PackMetadataResourcesExtension;

public interface PackMetadataResources extends AutoCloseable, PackMetadataResourcesExtension {
    // R196 has no loader-visible chat components for PackLocationInfo.
    String packId();

    Optional<KnownPack> knownPackInfo();

    IoSupplier<InputStream> getRootResource(String... path);

    <T> T getMetadataSection(MetadataSectionType<T> metadataSerializer) throws IOException;

    @Override
    void close();
}
