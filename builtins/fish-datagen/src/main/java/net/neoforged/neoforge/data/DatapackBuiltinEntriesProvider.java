package net.neoforged.neoforge.data;

import com.mojang.serialization.Codec;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.data.*;
import net.minecraft.resources.*;

public final class DatapackBuiltinEntriesProvider implements DataProvider {
    private final PackOutput output;
    private final HolderLookup.Provider lookup;
    private final Set<String> namespaces;
    private final Map<ResourceKey<?>,Entry<?>> entries = new LinkedHashMap<>();

    public DatapackBuiltinEntriesProvider(PackOutput output, HolderLookup.Provider lookup, Set<String> namespaces) {
        this.output = output;
        this.lookup = lookup;
        this.namespaces = Set.copyOf(namespaces);
    }

    public <T> DatapackBuiltinEntriesProvider add(ResourceKey<Registry<T>> key, Codec<T> codec) {
        if (entries.putIfAbsent(key,new Entry<>(key,codec)) != null)
            throw new IllegalArgumentException("Duplicate registry " + key);
        return this;
    }

    public String getName() { return "registry entries"; }

    public CompletableFuture<?> run(CachedOutput sink) {
        var ops = lookup.jsonOps();
        var tasks = new ArrayList<CompletableFuture<?>>();
        for (var entry : entries.values()) write(entry,ops,sink,tasks);
        return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
    }

    private record Entry<T>(ResourceKey<Registry<T>> key, Codec<T> codec) {}

    private <T> void write(Entry<T> entry, RegistryOps ops, CachedOutput sink, List<CompletableFuture<?>> tasks) {
        var registry = lookup.registryOrThrow(entry.key);
        var id = entry.key.identifier();
        String path = (id.getNamespace().equals("minecraft") ? "" : id.getNamespace()+"/")+id.getPath();
        var files = output.createPathProvider(PackOutput.Target.DATA_PACK,path);
        for (var name : registry.keySet()) {
            if (!namespaces.contains(name.getNamespace())) continue;
            var json = entry.codec.encodeStart(ops,registry.getValueOrThrow(name))
                    .getOrThrow(error -> new IllegalArgumentException(entry.key+" ["+name+"]: "+error));
            tasks.add(DataProvider.saveStable(sink,json,files.json(name)));
        }
    }
}
