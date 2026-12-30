package org.moddedmite.fishloader.builtin.highway.game.resources;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.HighwayDebug;

/** Collect the bootstrap registries and optional diagnostics for the R196 host. */
public final class StartupTags {
    private final HighwayResourceManager resources;
    private final List<MappedRegistry<?>> registries = new ArrayList<>();
    private final Map<String, Object> report = new TreeMap<>();

    public StartupTags() {
        try { resources = HighwayResourceManager.discover(null); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public HighwayResourceManager resources() { return resources; }
    public List<MappedRegistry<?>> registries() { return List.copyOf(registries); }
    public Map<String, Object> report() { return Map.copyOf(report); }

    public <T> Registry.PendingTags<T> load(MappedRegistry<T> registry) {
        registries.add(registry);
        var entries = read(registry, resources, HighwayDebug.REGISTRIES.enabled() ? report : null);
        return registry.prepareTagReload(new TagLoader.LoadResult<>(registry.key(), entries));
    }

    static <T> Map<TagKey<T>, List<Holder<T>>> read(
            Registry<T> registry, ResourceManager resources, Map<String, Object> report) {
        if (report == null) return TagLoader.loadTagsForRegistry(resources, registry.key(),
                (id, required) -> registry.get(id));
        var loader = new TagLoader<Holder<T>>((id, required) -> registry.get(id),
                Registries.tagsDirPath(registry.key()));
        var definitions = loader.load(resources);
        var built = loader.build(definitions);
        if (report != null) {
            var tags = new TreeMap<String, Object>();
            built.forEach((id, members) -> tags.put(id.toString(), Map.of(
                    "file", net.minecraft.resources.FileToIdConverter.json(Registries.tagsDirPath(registry.key())).idToFile(id).toString(),
                    "sources", definitions.get(id).stream().map(TagLoader.EntryWithSource::source).distinct().toList(),
                    "members", members.stream().map(h -> h.key().identifier().toString()).toList())));
            report.put(registry.key().identifier().toString(), tags);
        }
        return built.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                entry -> TagKey.create(registry.key(), entry.getKey()), Map.Entry::getValue));
    }
}
