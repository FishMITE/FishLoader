package net.neoforged.neoforge.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.data.*;
import net.minecraft.resources.*;
import net.neoforged.neoforge.common.conditions.ICondition;

public final class DatapackBuiltinEntriesProvider implements DataProvider {
    private final PackOutput output;
    private final HolderLookup.Provider lookup;
    private final Set<String> namespaces;
    private final Map<ResourceKey<?>,List<ICondition>> conditions = new LinkedHashMap<>();

    public DatapackBuiltinEntriesProvider withConditions(ResourceKey<?> key, ICondition... values) {
        conditions.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(List.of(values));
        return this;
    }

    private final Map<ResourceKey<?>,Entry<?>> entries = new LinkedHashMap<>();

    public DatapackBuiltinEntriesProvider(PackOutput output, HolderLookup.Provider lookup, Set<String> namespaces) {
        this.output = output;
        this.lookup = lookup;
        this.namespaces = Set.copyOf(namespaces);
    }

    public DatapackBuiltinEntriesProvider addEnchantments() {
        return add(net.minecraft.core.registries.Registries.ENCHANTMENT_DEFINITION,
                net.minecraft.world.item.enchantment.EnchantmentDefinition.CODEC);
    }

    public <T> DatapackBuiltinEntriesProvider add(ResourceKey<Registry<T>> key, Codec<T> codec) {
        if (entries.putIfAbsent(key,new Entry<>(key,codec)) != null)
            throw new IllegalArgumentException("Duplicate registry " + key);
        return this;
    }

    public String getName() { return "registry entries"; }

    public CompletableFuture<?> run(CachedOutput sink) {
        for (var key : conditions.keySet()) {
            if (!entries.containsKey(key.registryKey()) || !namespaces.contains(key.identifier().getNamespace())
                    || !lookup.registryOrThrow(key.registryKey()).containsKey(key.identifier()))
                throw new IllegalArgumentException("No generated entry for conditions on " + key);
        }
        var ops = lookup.jsonOps();
        var tasks = new ArrayList<CompletableFuture<?>>();
        for (var entry : entries.values()) write(entry,ops,sink,tasks);
        return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
    }

    private record Entry<T>(ResourceKey<Registry<T>> key, Codec<T> codec) {}

    private <T> void write(Entry<T> entry, RegistryOps ops, CachedOutput sink, List<CompletableFuture<?>> tasks) {
        var optional = lookup.lookupRegistry(entry.key);
        if (optional.isEmpty()) return;
        var registry = optional.get();
        var id = entry.key.identifier();
        String path = (id.getNamespace().equals("minecraft") ? "" : id.getNamespace()+"/")+id.getPath();
        var files = output.createPathProvider(PackOutput.Target.DATA_PACK,path);
        for (var name : registry.keySet()) {
            if (!namespaces.contains(name.getNamespace())) continue;
            var json = entry.codec.encodeStart(ops,registry.getValueOrThrow(name))
                    .getOrThrow(error -> new IllegalArgumentException(entry.key+" ["+name+"]: "+error));
            var guards = conditions.getOrDefault(ResourceKey.create(entry.key, name), List.of());
            if (id.toString().equals("minecraft:dimension")) dimension(sink.withConditions(guards),name,json.getAsJsonObject());
            tasks.add(DataProvider.saveStable(sink,json,files.json(name), guards));
        }
    }

    private static void reference(CachedOutput sink, Identifier owner, String field, String kind, JsonElement value) {
        if (value==null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("registry entries "+owner+" "+field+" requires a resource ID");
        var target = Identifier.tryParse(value.getAsString());
        if (target==null) throw new IllegalArgumentException("registry entries "+owner+" "+field+" invalid ID "+value);
        sink.file(owner,field,Path.of("data",target.getNamespace(),kind,target.getPath()+".json"));
    }

    private static void dimension(CachedOutput sink, Identifier owner, JsonObject stem) {
        reference(sink,owner,"$.type","dimension_type",stem.get("type"));
        if (stem.has("structure_sets")) {
            int idx = 0;
            for (var set : stem.getAsJsonArray("structure_sets"))
                reference(sink,owner,"$.structure_sets["+(idx++)+"]","worldgen/structure_set",set);
        }
        var generator = stem.getAsJsonObject("generator");
        String genType = Identifier.parse(generator.get("type").getAsString()).toString();
        if (!genType.equals("minecraft:noise")) return;
        reference(sink,owner,"$.generator.settings","worldgen/noise_settings",generator.get("settings"));
        var source = generator.getAsJsonObject("biome_source");
        String field = "$.generator.biome_source.";
        switch (Identifier.parse(source.get("type").getAsString()).toString()) {
            case "minecraft:fixed" -> reference(sink,owner,field+"biome","worldgen/biome",source.get("biome"));
            case "minecraft:multi_noise" -> {
                if (source.has("preset")) {
                    reference(sink,owner,field+"preset","worldgen/multi_noise_biome_source_parameter_list",source.get("preset"));
                } else {
                    int i = 0;
                    for (var entry : source.getAsJsonArray("biomes"))
                        reference(sink,owner,field+"biomes["+(i++)+"].biome","worldgen/biome",entry.getAsJsonObject().get("biome"));
                }
            }
        }
    }
}
