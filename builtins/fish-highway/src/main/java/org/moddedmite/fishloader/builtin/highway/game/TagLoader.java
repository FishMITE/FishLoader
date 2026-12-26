package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.JsonElement;
import com.google.gson.stream.JsonReader;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ConditionContext;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.xiaoyu233.fml.FishLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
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
    private final ConditionalOps<JsonElement> conditions;
    private final Map<Identifier, List<String>> sources = new LinkedHashMap<>();
    private final Map<Identifier, List<Entry>> definitions = new LinkedHashMap<>();
    private final Map<TagKey<T>, List<Holder.Reference<T>>> resolved = new LinkedHashMap<>();

    private TagLoader(Registry<T> registry, ConditionalOps<JsonElement> conditions) {
        this.conditions = conditions;
        this.registry = registry;
    }

    /** One data source order for all tables. Diagnostics are discarded after startup. */
    public static final class Startup {
        private final ConditionalOps<JsonElement> conditions = DataFiles.conditions(false);
        private final Map<String, List<Path>> roots = FishLoader.dataRoots();
        final Map<String, Object> report = new java.util.TreeMap<>();

        public <T> Map<TagKey<T>, List<Holder.Reference<T>>> load(Registry<T> registry) {
            var loader = new TagLoader<>(registry, conditions);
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
        var lookup = HolderLookup.Provider.create(registry);
        var context = ConditionContext.beforeTags(lookup, roots::containsKey);
        return new TagLoader<>(registry, new ConditionalOps<>(
                JsonOps.INSTANCE, lookup, context)).readAll(roots);
    }

    private Map<TagKey<T>, List<Holder.Reference<T>>> readAll(Map<String, List<Path>> roots) throws IOException {
        for (var mod : roots.entrySet()) {
            for (var root : mod.getValue()) scan(mod.getKey(), root);
        }
        for (var id : definitions.keySet()) resolve(id);
        return Collections.unmodifiableMap(resolved);
    }

    private void scan(String mod, Path root) throws IOException {
        String directory = net.neoforged.neoforge.registries.DataMapLoader.getFolderLocation(registry.key().identifier());
        try (var namespaces = Files.list(root)) {
            for (var namespace : namespaces.sorted().toList()) {
                Path tags = namespace.resolve("tags");
                Path folder = tags;
                for (String part : directory.split("/", -1)) {
                    if (part.isEmpty() || part.equals(".") || part.equals(".."))
                        throw new IOException("Invalid registry folder " + directory);
                    folder = folder.resolve(part);
                    if (Files.isSymbolicLink(folder)) throw new IOException("Linked tag directory " + folder);
                }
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
                            read(id, file, mod, source);
                        } catch (IOException | RuntimeException e) {
                            throw new IOException("Invalid tag in " + source + ": " + e.getMessage(), e);
                        }
                    }
                }
            }
        }
    }

    private void read(Identifier id, Path file, String mod, String source) throws IOException {
        try (var json = new JsonReader(Files.newBufferedReader(file))) {
            var active = DataFiles.REPORT.filter(conditions, DataFiles.readObject(json), mod,
                    "tags/" + registry.key().identifier().getPath(), id, source);
            if (active.isEmpty()) return;
            var definition = TagFileReader.read(active.get().getAsJsonObject());
            var merged = definitions.computeIfAbsent(id, ignored -> new ArrayList<>());
            var files = sources.computeIfAbsent(id, ignored -> new ArrayList<>());
            if (definition.replace()) {
                merged.clear();
                files.clear();
            }
            files.add(source);
            int index = 0;
            for (var entry : definition.values()) {
                merged.add(new Entry(entry.id(), entry.nested(), entry.required(),
                        source + " $.values[" + index++ + "]"));
            }
        }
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
