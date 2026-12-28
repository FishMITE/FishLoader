package org.moddedmite.fishloader.builtin.highway.game;

import org.moddedmite.fishloader.builtin.highway.api.diagnostics.HighwayDebug;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ConditionContext;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;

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
        final PackResources resources;
        final List<MappedRegistry<?>> registries = new ArrayList<>();

        Startup() {
            try { resources = PackResources.discover(null); }
            catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        final Map<String, Object> report = new java.util.TreeMap<>();

        public <T> Map<TagKey<T>, List<Holder.Reference<T>>> load(MappedRegistry<T> registry) {
            registries.add(registry);
            var loader = new TagLoader<>(registry, conditions);
            try {
                var result = loader.readAll(resources, DataFiles.REPORT);
                if (HighwayDebug.REGISTRIES.enabled()) {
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
                JsonOps.INSTANCE, lookup, context)).readAll(PackResources.read(roots, List.of(), null), null);
    }

    static <T> void stage(MappedRegistry<T> registry, PackResources resources, ConditionalOps<JsonElement> conditions,
                          MappedRegistry.DataMaps.Batch batch) throws IOException {
        batch.tags(registry, new TagLoader<>(registry, conditions).readAll(resources, null));
    }

    private Map<TagKey<T>, List<Holder.Reference<T>>> readAll(PackResources resources,
                                                               ConditionDiagnostics report) throws IOException {
        String directory = "tags/" + net.neoforged.neoforge.registries.DataMapLoader.getFolderLocation(registry.key().identifier());
        for (var file : resources.list(directory)) {
            var id = file.id(directory);
            String source = file.origin();
            try (var json = file.reader()) {
                var body = DataFiles.readObject(json);
                var active = report == null ? conditions.filter(body)
                        : report.filter(conditions, body, file.pack, directory, id, source);
                file.decision = active.isPresent() ? "active" : "condition_false";
                if (active.isEmpty()) continue;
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
            } catch (IOException | RuntimeException e) {
                throw new IOException("Invalid tag in " + source + ": " + e.getMessage(), e);
            }
        }
        for (var id : definitions.keySet()) resolve(id);
        return Collections.unmodifiableMap(resolved);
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
