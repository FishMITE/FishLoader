package net.minecraft.server.packs;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.resources.IoSupplier;

public class OverlayedPackResources implements PackResources {
    private final PackMetadataResources primaryPackMetadataResources;
    private final List<PackResources> packResourcesStack;

    public OverlayedPackResources(PackResources primaryPackResources, List<PackResources> overlayPackResources) {
        this.primaryPackMetadataResources = primaryPackResources;
        List<PackResources> stack = new ArrayList<>(overlayPackResources.size() + 1);
        stack.addAll(overlayPackResources.reversed());
        stack.add(primaryPackResources);
        this.packResourcesStack = List.copyOf(stack);
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return this.primaryPackMetadataResources.getRootResource(path);
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
        for (PackResources packResources : this.packResourcesStack) {
            IoSupplier<InputStream> resource = packResources.getResource(type, location);
            if (resource != null) {
                return resource;
            }
        }

        return null;
    }

    @Override
    public void listResources(PackType type, String namespace, String directory, PackResources.ResourceOutput output) {
        Map<Identifier, IoSupplier<InputStream>> result = new HashMap<>();

        for (PackResources packResources : this.packResourcesStack) {
            packResources.listResources(type, namespace, directory, result::putIfAbsent);
        }

        result.forEach(output);
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> result = new HashSet<>();

        for (PackResources overlayPackResource : this.packResourcesStack) {
            result.addAll(overlayPackResource.getNamespaces(type));
        }

        return result;
    }

    @Override
    public <T> T getMetadataSection(MetadataSectionType<T> metadataSerializer) throws IOException {
        return this.primaryPackMetadataResources.getMetadataSection(metadataSerializer);
    }

    @Override
    public String packId() {
        return this.primaryPackMetadataResources.packId();
    }

    @Override
    public Optional<KnownPack> knownPackInfo() {
        return this.primaryPackMetadataResources.knownPackInfo();
    }

    @Override
    public void close() {
        this.packResourcesStack.forEach(PackMetadataResources::close);
    }
}
