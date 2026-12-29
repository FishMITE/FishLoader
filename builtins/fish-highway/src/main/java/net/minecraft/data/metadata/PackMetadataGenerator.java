package net.minecraft.data.metadata;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;

public final class PackMetadataGenerator implements DataProvider {
    public static final int DEFAULT_PACK_FORMAT = 48;

    private record Overlay(String directory, int minInclusive, int maxInclusive) {}

    private final PackOutput output;
    private final Map<String, JsonElement> sections = new LinkedHashMap<>();
    private final List<Overlay> overlays = new ArrayList<>();

    public PackMetadataGenerator(PackOutput output) {
        this.output = Objects.requireNonNull(output, "output");
    }

    public static PackMetadataGenerator forFeaturePack(PackOutput output, String description) {
        return forFeaturePack(output, description, DEFAULT_PACK_FORMAT);
    }

    public static PackMetadataGenerator forFeaturePack(PackOutput output, String description, int packFormat) {
        Objects.requireNonNull(description, "description");
        if (packFormat < 1) throw new IllegalArgumentException("Invalid pack format: " + packFormat);
        var pack = new JsonObject();
        pack.addProperty("description", description);
        pack.addProperty("pack_format", packFormat);
        return new PackMetadataGenerator(output).addRawSection("pack", pack);
    }

    public PackMetadataGenerator addOverlay(String directory, int minInclusive, int maxInclusive) {
        if (directory == null || directory.isBlank() || directory.contains("..") || directory.startsWith("/") || directory.startsWith("\\")) {
            throw new IllegalArgumentException("Invalid overlay directory: " + directory);
        }
        if (minInclusive < 1 || maxInclusive < minInclusive) {
            throw new IllegalArgumentException("Invalid overlay format range: " + minInclusive + ".." + maxInclusive);
        }
        overlays.add(new Overlay(directory, minInclusive, maxInclusive));
        return this;
    }

    public PackMetadataGenerator addRawSection(String key, JsonElement value) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("Empty metadata section key");
        sections.put(key, Objects.requireNonNull(value, "value").deepCopy());
        return this;
    }

    @Override
    public String getName() {
        return "Pack Metadata";
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        var json = new JsonObject();
        sections.forEach(json::add);
        if (!overlays.isEmpty()) {
            var entries = new JsonArray();
            for (var overlay : overlays) {
                var obj = new JsonObject();
                obj.addProperty("directory", overlay.directory());
                var formats = new JsonObject();
                formats.addProperty("min_inclusive", overlay.minInclusive());
                formats.addProperty("max_inclusive", overlay.maxInclusive());
                obj.add("formats", formats);
                entries.add(obj);
            }
            var section = new JsonObject();
            section.add("entries", entries);
            json.add("overlays", section);
        }
        return DataProvider.saveStable(cache, json, output.root().resolve("pack.mcmeta"));
    }
}
