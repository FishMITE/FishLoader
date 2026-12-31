package org.moddedmite.fishloader.builtin.resource.game;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.MetadataSection;
import net.minecraft.MetadataSerializer;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceMetadata;

/** Keep 26.4's selected metadata supplier and let R196 decode its own animation and texture sections. */
public final class NativeResource implements net.minecraft.Resource {
    private final Resource resource;
    private final MetadataSerializer serializer;
    private final InputStream input;
    private final Map<String, MetadataSection> sections = new HashMap<>();

    public NativeResource(Resource resource, MetadataSerializer serializer) throws IOException {
        this.serializer = serializer;
        this.resource = resource;
        this.input = resource.open();
    }

    @Override public InputStream getInputStream() { return input; }

    private ResourceMetadata metadata() {
        try {
            return resource.metadata();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read metadata from " + resource.sourcePackId(), e);
        }
    }

    @Override public boolean hasMetadata() { return metadata() != ResourceMetadata.EMPTY; }

    @Override public MetadataSection getMetadata(String name) {
        if (!hasMetadata()) return null;
        return sections.computeIfAbsent(name, key -> {
            var section = metadata().getSection(new MetadataSectionType<>(key, Codec.PASSTHROUGH));
            if (section.isEmpty()) return null;
            var root = new JsonObject();
            root.add(key, section.get().convert(JsonOps.INSTANCE).getValue());
            return serializer.parseMetadataSection(key, root);
        });
    }
}
