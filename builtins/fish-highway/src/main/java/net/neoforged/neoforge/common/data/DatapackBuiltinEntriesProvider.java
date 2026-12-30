package net.neoforged.neoforge.common.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.*;
import net.minecraft.resources.*;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.enchantment.EnchantmentDefinition;
import net.minecraft.world.timeline.Timeline;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;

public final class DatapackBuiltinEntriesProvider implements DataProvider {
    private static final Map<ResourceKey<?>, Supplier<Codec<?>>> BUILTIN_CODECS = buildBuiltinCatalog();

    private static Map<ResourceKey<?>, Supplier<Codec<?>>> buildBuiltinCatalog() {
        var map = new LinkedHashMap<ResourceKey<?>, Supplier<Codec<?>>>();
        for (var type : WorldgenRegistries.TYPES) {
            Codec<?> codec = type.codec();
            map.put(type.key(), () -> codec);
        }
        map.put(Registries.WORLD_CLOCK, () -> WorldClock.DIRECT_CODEC);
        map.put(Registries.TIMELINE, () -> Timeline.DIRECT_CODEC);
        map.put(Registries.DAMAGE_TYPE, () -> DamageType.CODEC);
        map.put(ModifierData.BIOME, () -> ModifierData.CODEC);
        map.put(ModifierData.STRUCTURE, () -> ModifierData.CODEC);
        // Lazy so headless datagen never loads R196 EnumRarity unless enchantment definitions are actually used.
        map.put(Registries.ENCHANTMENT_DEFINITION, () -> EnchantmentDefinition.CODEC);
        return Collections.unmodifiableMap(map);
    }

    @SuppressWarnings("unchecked")
    public static <T> Optional<Codec<T>> builtinCodec(ResourceKey<? extends Registry<T>> key) {
        var supplier = BUILTIN_CODECS.get(key);
        return supplier == null ? Optional.empty() : Optional.of((Codec<T>) supplier.get());
    }

    private final PackOutput output;
    private final CompletableFuture<HolderLookup.Provider> lookup;
    private final Set<String> namespaces;
    private final Set<ResourceKey<?>> onlyKeys;
    private final Map<ResourceKey<?>, List<ICondition>> conditions = new LinkedHashMap<>();
    private final Map<ResourceKey<?>, Entry<?>> entries = new LinkedHashMap<>();

    public DatapackBuiltinEntriesProvider(PackOutput output, HolderLookup.Provider lookup, Set<String> namespaces) {
        this(output, CompletableFuture.completedFuture(Objects.requireNonNull(lookup, "lookup")), namespaces, null);
    }

    public DatapackBuiltinEntriesProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup, Set<String> namespaces) {
        this(output, Objects.requireNonNull(lookup, "lookup"), namespaces, null);
    }

    public DatapackBuiltinEntriesProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                                          RegistrySetBuilder builder, Set<String> namespaces) {
        this(output, Objects.requireNonNull(lookup, "lookup").thenApply(base ->
                builder == null ? base : builder.build().withFallback(base)), namespaces, null);
    }

    public DatapackBuiltinEntriesProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                                          Set<String> namespaces, Set<ResourceKey<?>> onlyKeys) {
        this.output = Objects.requireNonNull(output, "output");
        this.lookup = Objects.requireNonNull(lookup, "lookup");
        this.namespaces = Set.copyOf(namespaces);
        this.onlyKeys = onlyKeys == null ? null : Set.copyOf(onlyKeys);
    }

    public CompletableFuture<HolderLookup.Provider> getRegistryProvider() {
        return lookup;
    }

    public DatapackBuiltinEntriesProvider withConditions(ResourceKey<?> key, ICondition... values) {
        conditions.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(List.of(values));
        return this;
    }

    public DatapackBuiltinEntriesProvider addEnchantments() {
        return add(Registries.ENCHANTMENT_DEFINITION, EnchantmentDefinition.CODEC);
    }

    public DatapackBuiltinEntriesProvider addBuiltinRegistries() {
        for (var type : WorldgenRegistries.TYPES) {
            addType(type);
        }
        addIfAbsent(Registries.WORLD_CLOCK, WorldClock.DIRECT_CODEC);
        addIfAbsent(Registries.TIMELINE, Timeline.DIRECT_CODEC);
        addIfAbsent(Registries.DAMAGE_TYPE, DamageType.CODEC);
        addIfAbsent(ModifierData.BIOME, ModifierData.CODEC);
        addIfAbsent(ModifierData.STRUCTURE, ModifierData.CODEC);
        return this;
    }

    private <T> void addType(WorldgenRegistries.Type<T> type) {
        addIfAbsent(type.key(), type.codec());
    }

    private <T> void addIfAbsent(ResourceKey<Registry<T>> key, Codec<T> codec) {
        entries.putIfAbsent(key, new Entry<>(key, codec));
    }

    public <T> DatapackBuiltinEntriesProvider add(ResourceKey<Registry<T>> key, Codec<T> codec) {
        if (entries.putIfAbsent(key, new Entry<>(key, codec)) != null)
            throw new IllegalArgumentException("Duplicate registry " + key);
        return this;
    }

    @Override
    public String getName() { return "registry entries"; }

    @Override
    public CompletableFuture<?> run(CachedOutput sink) {
        return lookup.thenCompose(provider -> {
            // Auto-add lazy enchantment definitions if present in lookup and not explicitly added.
            if (!entries.containsKey(Registries.ENCHANTMENT_DEFINITION)
                    && provider.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).isPresent()) {
                addEnchantments();
            }
            for (var key : conditions.keySet()) {
                if (!entries.containsKey(key.registryKey()) || !namespaces.contains(key.identifier().getNamespace())
                        || (onlyKeys != null && !onlyKeys.contains(key))
                        || !provider.registryOrThrow(key.registryKey()).containsKey(key.identifier()))
                    throw new IllegalArgumentException("No generated entry for conditions on " + key);
            }
            var ops = provider.jsonOps();
            var tasks = new ArrayList<CompletableFuture<?>>();
            for (var entry : entries.values()) write(entry, provider, ops, sink, tasks);
            return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
        });
    }

    private record Entry<T>(ResourceKey<Registry<T>> key, Codec<T> codec) {}

    private <T> void write(Entry<T> entry, HolderLookup.Provider provider, RegistryOps<com.google.gson.JsonElement> ops, CachedOutput sink, List<CompletableFuture<?>> tasks) {
        var optional = provider.lookupRegistry(entry.key);
        if (optional.isEmpty()) return;
        var registry = optional.get();
        var id = entry.key.identifier();
        String path = (id.getNamespace().equals("minecraft") ? "" : id.getNamespace() + "/") + id.getPath();
        var files = output.createPathProvider(PackOutput.Target.DATA_PACK, path);
        for (var name : registry.keySet()) {
            if (!namespaces.contains(name.getNamespace())) continue;
            var entryKey = ResourceKey.create(entry.key, name);
            if (onlyKeys != null && !onlyKeys.contains(entryKey)) continue;
            var json = entry.codec.encodeStart(ops, registry.getValueOrThrow(name))
                    .getOrThrow(error -> new IllegalArgumentException(entry.key + " [" + name + "]: " + error));
            var guards = conditions.getOrDefault(entryKey, List.of());
            var tracked = sink.withConditions(guards);
            switch (id.toString()) {
                case "minecraft:dimension" -> dimension(tracked, name, json.getAsJsonObject());
                case "minecraft:dimension_type" -> dimensionType(tracked, name, json.getAsJsonObject());
                case "minecraft:timeline" -> timeline(tracked, name, json.getAsJsonObject());
            }
            tasks.add(DataProvider.saveStable(sink, json, files.json(name), guards));
        }
    }

    private static void reference(CachedOutput sink, Identifier owner, String field, String kind, JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("registry entries " + owner + " " + field + " requires a resource ID");
        var target = Identifier.tryParse(value.getAsString());
        if (target == null) throw new IllegalArgumentException("registry entries " + owner + " " + field + " invalid ID " + value);
        sink.file(owner, field, Path.of("data", target.getNamespace(), kind, target.getPath() + ".json"));
    }

    private static void dimension(CachedOutput sink, Identifier owner, JsonObject stem) {
        reference(sink, owner, "$.type", "dimension_type", stem.get("type"));
        if (stem.has("structure_sets")) {
            int idx = 0;
            for (var set : stem.getAsJsonArray("structure_sets"))
                reference(sink, owner, "$.structure_sets[" + (idx++) + "]", "worldgen/structure_set", set);
        }
        var generator = stem.getAsJsonObject("generator");
        String genType = Identifier.parse(generator.get("type").getAsString()).toString();
        if (!genType.equals("minecraft:noise")) return;
        reference(sink, owner, "$.generator.settings", "worldgen/noise_settings", generator.get("settings"));
        var source = generator.getAsJsonObject("biome_source");
        String field = "$.generator.biome_source.";
        switch (Identifier.parse(source.get("type").getAsString()).toString()) {
            case "minecraft:fixed" -> reference(sink, owner, field + "biome", "worldgen/biome", source.get("biome"));
            case "minecraft:multi_noise" -> {
                if (source.has("preset")) {
                    reference(sink, owner, field + "preset", "worldgen/multi_noise_biome_source_parameter_list", source.get("preset"));
                } else {
                    int i = 0;
                    for (var entry : source.getAsJsonArray("biomes"))
                        reference(sink, owner, field + "biomes[" + (i++) + "].biome", "worldgen/biome", entry.getAsJsonObject().get("biome"));
                }
            }
        }
    }

    private static void dimensionType(CachedOutput sink, Identifier owner, JsonObject type) {
        if (type.has("default_clock")) {
            reference(sink, owner, "$.default_clock", "world_clock", type.get("default_clock"));
        }
        if (type.has("timelines")) {
            var timelines = type.get("timelines");
            if (timelines.isJsonArray()) {
                int i = 0;
                for (var entry : timelines.getAsJsonArray()) {
                    reference(sink, owner, "$.timelines[" + (i++) + "]", "timeline", entry);
                }
            } else {
                reference(sink, owner, "$.timelines", "timeline", timelines);
            }
        }
    }

    private static void timeline(CachedOutput sink, Identifier owner, JsonObject timeline) {
        reference(sink, owner, "$.clock", "world_clock", timeline.get("clock"));
    }
}
