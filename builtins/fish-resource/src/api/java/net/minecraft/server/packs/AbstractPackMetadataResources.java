package net.minecraft.server.packs;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceMetadata;

public abstract class AbstractPackMetadataResources implements PackMetadataResources {
    private final String packId;
    private final Optional<KnownPack> knownPackInfo;
    private ResourceMetadata metadata;

    protected AbstractPackMetadataResources(String packId, Optional<KnownPack> knownPackInfo) {
        this.packId = java.util.Objects.requireNonNull(packId);
        this.knownPackInfo = java.util.Objects.requireNonNull(knownPackInfo);
    }

    @Override
    public <T> T getMetadataSection(MetadataSectionType<T> metadataSerializer) throws IOException {
        if (this.metadata == null) {
            this.metadata = loadMetadata(this);
        }

        return this.metadata.getSection(metadataSerializer).orElse(null);
    }

    public static ResourceMetadata loadMetadata(PackMetadataResources packResources) throws IOException {
        IoSupplier<InputStream> metadata = packResources.getRootResource("pack.mcmeta");
        if (metadata == null) {
            return ResourceMetadata.EMPTY;
        }

        try (InputStream resource = metadata.get()) {
            return ResourceMetadata.fromJsonStream(resource);
        }
    }

    @Override
    public String packId() {
        return this.packId;
    }

    @Override
    public Optional<KnownPack> knownPackInfo() {
        return this.knownPackInfo;
    }

    @Override
    public String toString() {
        // Neo: print pack type and ID
        return String.format(java.util.Locale.ROOT, "%s: %s", this.getClass().getName(), this.packId);
    }
}
