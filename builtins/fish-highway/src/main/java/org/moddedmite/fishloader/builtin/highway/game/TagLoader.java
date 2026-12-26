package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.xiaoyu233.fml.FishLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads one registry's tag files in pack order. Resolution never mutates the registry. */
public final class TagLoader<T> {
    private record Entry(Identifier id, boolean nested, boolean required, String source) {}

    private final Registry<T> registry;
    private final Map<Identifier, List<String>> sources = new LinkedHashMap<>();
    private final Map<Identifier, List<Entry>> definitions = new LinkedHashMap<>();
    private final Map<TagKey<T>, List<Holder.Reference<T>>> resolved = new LinkedHashMap<>();

    private TagLoader(Registry<T> registry) {
        this.registry = registry;
    }

    /** One data source order for all six tables. Diagnostics are discarded after startup. */
    public static final class Startup {
        private final Map<String, List<Path>> roots = FishLoader.dataRoots();
        final Map<String, Object> report = new java.util.TreeMap<>();

        public <T> Map<TagKey<T>, List<Holder.Reference<T>>> load(Registry<T> registry) {
            var loader = new TagLoader<>(registry);
            try {
                var result = loader.readAll(roots);
                if (Boolean.getBoolean("fish.debug.dumpRegistries")) {
                    var tags = new java.util.TreeMap<String, Object>();
                    result.forEach((key, members) -> tags.put(key.identifier().toString(), Map.of(
                            "sources", loader.sources.get(key.identifier()),
                            "members", members.stream().map(h -> h.key().identifier().toString()).toList())));
                    report.put(registry.key().identifier().toString(), tags);
                }
                return result;
            } catch (IOException e) {
                throw new java.io.UncheckedIOException("Cannot load tags for " + registry.key() + ": " + e.getMessage(), e);
            }
        }
    }

    static <T> Map<TagKey<T>, List<Holder.Reference<T>>> load(
            Registry<T> registry, Map<String, List<Path>> roots) throws IOException {
        return new TagLoader<>(registry).readAll(roots);
    }

    private Map<TagKey<T>, List<Holder.Reference<T>>> readAll(Map<String, List<Path>> roots) throws IOException {
        for (var mod : roots.entrySet()) {
            for (var root : mod.getValue()) scan(mod.getKey(), root);
        }
        for (var id : definitions.keySet()) resolve(id);
        return Collections.unmodifiableMap(resolved);
    }

    private void scan(String mod, Path root) throws IOException {
        String directory = registry.key().identifier().getPath();
        try (var namespaces = Files.list(root)) {
            for (var namespace : namespaces.sorted().toList()) {
                Path tags = namespace.resolve("tags");
                Path folder = tags.resolve(directory);
                if (!Files.isDirectory(namespace, LinkOption.NOFOLLOW_LINKS)
                        || !Files.isDirectory(tags, LinkOption.NOFOLLOW_LINKS)
                        || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) continue;
                try (var files = Files.walk(folder)) {
                    for (var file : files.filter(p -> p.toString().endsWith(".json"))
                            .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                        String path = folder.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
                        String source = mod + " " + file;
                        try {
                            var id = Identifier.fromNamespaceAndPath(namespace.getFileName().toString(),
                                    path.substring(0, path.length() - 5));
                            if (id.getPath().isEmpty()) throw new IllegalArgumentException("Empty tag path");
                            read(id, file, source);
                        } catch (IOException | RuntimeException e) {
                            throw new IOException("Invalid tag in " + source + ": " + e.getMessage(), e);
                        }
                    }
                }
            }
        }
    }

    private void read(Identifier id, Path file, String source) throws IOException {
        try (var json = new JsonReader(Files.newBufferedReader(file))) {
            json.setStrictness(Strictness.STRICT);
            json.beginObject();
            var fields = new HashSet<String>();
            var entries = new ArrayList<Entry>();
            boolean replace = false;
            while (json.hasNext()) {
                switch (field(json, fields)) {
                    case "replace" -> replace = json.nextBoolean();
                    case "values" -> {
                        json.beginArray();
                        while (json.hasNext()) entries.add(entry(json, source + " " + json.getPath()));
                        json.endArray();
                    }
                    default -> throw new IOException("Unknown tag field " + json.getPath());
                }
            }
            json.endObject();
            if (!fields.contains("values") || json.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("Expected one tag object with values");
            }
            var merged = definitions.computeIfAbsent(id, ignored -> new ArrayList<>());
            var files = sources.computeIfAbsent(id, ignored -> new ArrayList<>());
            if (replace) {
                merged.clear();
                files.clear();
            }
            files.add(source);
            merged.addAll(entries);
        }
    }

    private static String field(JsonReader json, Set<String> seen) throws IOException {
        String name = json.nextName();
        if (!seen.add(name)) throw new IOException("Duplicate field " + json.getPath());
        return name;
    }

    private static Entry entry(JsonReader json, String source) throws IOException {
        boolean required = true;
        String name = null;
        if (json.peek() == JsonToken.STRING) {
            name = json.nextString();
        } else {
            json.beginObject();
            var fields = new HashSet<String>();
            while (json.hasNext()) {
                switch (field(json, fields)) {
                    case "id" -> {
                        if (json.peek() != JsonToken.STRING) throw new IOException("Expected string at " + json.getPath());
                        name = json.nextString();
                    }
                    case "required" -> required = json.nextBoolean();
                    default -> throw new IOException("Unknown entry field " + json.getPath());
                }
            }
            json.endObject();
        }
        if (name == null) throw new IOException("Missing id at " + source);
        boolean nested = name.startsWith("#");
        var id = Identifier.parse(nested ? name.substring(1) : name);
        if (id.getPath().isEmpty()) throw new IOException("Empty reference at " + source);
        return new Entry(id, nested, required, source);
    }

    // Explicit frames keep long chains of nested tags off the JVM call stack.
    private final class Frame {
        final Iterator<Entry> entries;
        final Set<Holder.Reference<T>> members = new LinkedHashSet<>();

        Frame(Identifier id) {
            entries = definitions.get(id).iterator();
        }
    }

    private void resolve(Identifier start) {
        if (resolved.containsKey(TagKey.create(registry.key(), start))) return;
        var active = new LinkedHashMap<Identifier, Frame>();
        active.put(start, new Frame(start));
        while (!active.isEmpty()) {
            var current = active.lastEntry();
            var frame = current.getValue();
            if (!frame.entries.hasNext()) {
                var members = List.copyOf(frame.members);
                resolved.put(TagKey.create(registry.key(), current.getKey()), members);
                active.pollLastEntry();
                if (!active.isEmpty()) active.lastEntry().getValue().members.addAll(members);
                continue;
            }
            var entry = frame.entries.next();
            if (entry.nested() && definitions.containsKey(entry.id())) {
                var child = resolved.get(TagKey.create(registry.key(), entry.id()));
                if (child != null) frame.members.addAll(child);
                else if (active.containsKey(entry.id())) {
                    throw new IllegalArgumentException("Tag cycle in " + registry.key() + " " + active.keySet()
                            + " -> #" + entry.id() + " at " + entry.source());
                } else active.put(entry.id(), new Frame(entry.id()));
                continue;
            }
            if (!entry.nested()) {
                var holder = registry.getHolder(entry.id());
                if (holder.isPresent()) {
                    frame.members.add(holder.get());
                    continue;
                }
            }
            if (entry.required()) throw new IllegalArgumentException("Missing " + (entry.nested() ? "#" : "")
                    + entry.id() + " in " + registry.key() + " " + active.keySet() + " at " + entry.source());
        }
    }
}
