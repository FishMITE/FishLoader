package org.moddedmite.fishloader.builtin.highway.game.resources;

import org.moddedmite.fishloader.builtin.highway.api.diagnostics.HighwayDebug;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.neoforged.neoforge.common.conditions.ConditionContext;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;

/** Reads one registry's tag files in pack order. Resolution never mutates the registry. */
public final class HighwayTags<T> {
    private final Registry<T> registry;
    private final ConditionalOps<JsonElement> conditions;
    private final Map<Identifier, List<String>> sources = new LinkedHashMap<>();

    private HighwayTags(Registry<T> registry, ConditionalOps<JsonElement> conditions) {
        this.conditions = conditions;
        this.registry = registry;
    }

    /** One data source order for all tables. Diagnostics are discarded after startup. */
    public static final class Startup {
        private final ConditionalOps<JsonElement> conditions = DataFiles.conditions(false);
        private final HighwayResourceManager resources;
        private final List<MappedRegistry<?>> registries = new ArrayList<>();

        public Startup() {
            try { resources = HighwayResourceManager.discover(null); }
            catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        public HighwayResourceManager resources() { return resources; }
        public List<MappedRegistry<?>> registries() { return List.copyOf(registries); }
        public Map<String, Object> report() { return Map.copyOf(report); }
        private final Map<String, Object> report = new java.util.TreeMap<>();

        public <T> Map<TagKey<T>, List<Holder.Reference<T>>> load(MappedRegistry<T> registry) {
            registries.add(registry);
            var loader = new HighwayTags<>(registry, conditions);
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
        return new HighwayTags<>(registry, new ConditionalOps<>(
                JsonOps.INSTANCE, lookup, context)).readAll(HighwayResourceManager.read(roots, List.of(), null), null);
    }

    public static <T> void stage(MappedRegistry<T> registry, HighwayResourceManager resources, ConditionalOps<JsonElement> conditions,
                          MappedRegistry.DataMaps.Batch batch) throws IOException {
        batch.tags(registry, new HighwayTags<>(registry, conditions).readAll(resources, null));
    }

    private Map<TagKey<T>, List<Holder.Reference<T>>> readAll(HighwayResourceManager resources,
                                                               ConditionDiagnostics report) throws IOException {
        var definitions = new LinkedHashMap<Identifier, List<TagLoader.EntryWithSource>>();
        String directory = "tags/" + net.neoforged.neoforge.registries.DataMapLoader.getFolderLocation(registry.key().identifier());
        for (var file : resources.list(directory)) {
            var id = file.id(directory);
            String source = file.origin();
            try (var json = file.reader()) {
                var body = DataFiles.readObject(json);
                var active = report == null ? conditions.filter(body)
                        : report.filter(conditions, body, file.sourcePackId(), directory, id, source);
                file.recordCondition(active.isPresent());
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
                    merged.add(new TagLoader.EntryWithSource(entry,
                            source + " $.values[" + index++ + "]"));
                }
            } catch (IOException | RuntimeException e) {
                throw new IOException("Invalid tag in " + source + ": " + e.getMessage(), e);
            }
        }
        return new TagLoader<>(registry).build(definitions);
    }
}
