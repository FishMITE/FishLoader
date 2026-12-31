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
import net.minecraft.advancements.Advancement;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.entries.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.NormalCraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.enchantment.EnchantmentDefinition;
import net.minecraft.world.timeline.Timeline;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.StructureModifier;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;

public final class DatapackBuiltinEntriesProvider implements DataProvider {
    private static final Map<ResourceKey<?>, Supplier<Codec<?>>> BUILTIN_CODECS = buildBuiltinCatalog();

    private static Map<ResourceKey<?>, Supplier<Codec<?>>> buildBuiltinCatalog() {
        var map = new LinkedHashMap<ResourceKey<?>, Supplier<Codec<?>>>();
        for (var type : WorldgenRegistries.TYPES) {
            Codec<?> codec = type.codec();
            map.put(type.key(), () -> codec);
        }
        for (var type : RegistryDataLoader.RELOADABLE_REGISTRIES) map.put(type.key(), type::elementCodec);
        map.put(Registries.WORLD_CLOCK, () -> WorldClock.DIRECT_CODEC);
        map.put(Registries.TIMELINE, () -> Timeline.DIRECT_CODEC);
        map.put(Registries.DAMAGE_TYPE, () -> DamageType.DIRECT_CODEC);
        map.put(NeoForgeRegistries.Keys.BIOME_MODIFIERS, () -> BiomeModifier.DIRECT_CODEC);
        map.put(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS, () -> StructureModifier.DIRECT_CODEC);
        // Lazy so headless datagen never loads R196 EnumRarity unless enchantment definitions are actually used.
        map.put(Registries.ENCHANTMENT, () -> EnchantmentDefinition.CODEC);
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
        return add(Registries.ENCHANTMENT, EnchantmentDefinition.CODEC);
    }

    public DatapackBuiltinEntriesProvider addBuiltinRegistries() {
        for (var type : WorldgenRegistries.TYPES) {
            addType(type);
        }
        for (var type : RegistryDataLoader.RELOADABLE_REGISTRIES) type.runWithArguments(this::addIfAbsent);
        addIfAbsent(Registries.WORLD_CLOCK, WorldClock.DIRECT_CODEC);
        addIfAbsent(Registries.TIMELINE, Timeline.DIRECT_CODEC);
        addIfAbsent(Registries.DAMAGE_TYPE, DamageType.DIRECT_CODEC);
        addIfAbsent(NeoForgeRegistries.Keys.BIOME_MODIFIERS, BiomeModifier.DIRECT_CODEC);
        addIfAbsent(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS, StructureModifier.DIRECT_CODEC);
        return this;
    }

    private <T> void addType(WorldgenRegistries.Type<T> type) {
        addIfAbsent(type.key(), type.codec());
    }

    private <T> void addIfAbsent(ResourceKey<? extends Registry<T>> key, Codec<T> codec) {
        entries.putIfAbsent(key, new Entry<>(ResourceKey.createRegistryKey(key.identifier()), codec));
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
            if (!entries.containsKey(Registries.ENCHANTMENT)
                    && provider.lookup(Registries.ENCHANTMENT).isPresent()) {
                addEnchantments();
            }
            for (var key : conditions.keySet()) {
                if (!entries.containsKey(key.registryKey()) || !namespaces.contains(key.identifier().getNamespace())
                        || (onlyKeys != null && !onlyKeys.contains(key))
                        || provider.lookupOrThrow(key.registryKey()).listElementIds().noneMatch(key::equals))
                    throw new IllegalArgumentException("No generated entry for conditions on " + key);
            }
            if (entries.containsKey(Registries.ADVANCEMENT)) {
                provider.lookup(Registries.ADVANCEMENT).ifPresent(registry -> {
                    var definitions = new LinkedHashMap<Identifier, Advancement>();
                    registry.listElements().forEach(holder -> definitions.put(holder.key().identifier(), holder.value()));
                    for (var start : definitions.keySet()) {
                        var path = new LinkedHashSet<Identifier>();
                        for (var id = start; id != null;) {
                            if (!path.add(id)) throw new IllegalArgumentException("Advancement cycle " + path + " -> " + id);
                            var value = definitions.get(id);
                            if (value == null) throw new IllegalArgumentException("Missing advancement parent " + path);
                            id = value.parent().orElse(null);
                        }
                    }
                });
            }
            if (entries.containsKey(Registries.LOOT_TABLE)) validateLootTables(provider);
            var ops = provider.jsonOps();
            var tasks = new ArrayList<CompletableFuture<?>>();
            for (var entry : entries.values()) write(entry, provider, ops, sink, tasks);
            return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
        });
    }

    private static void validateAdvancement(CachedOutput cache, Identifier id, Advancement value) {
        value.display().ifPresent(display -> {
            display.background().map(net.minecraft.core.ClientAsset::id).filter(texture -> !texture.getNamespace().equals("minecraft"))
                    .ifPresent(texture -> cache.file(id, "display.background", Path.of("assets", texture.getNamespace(),
                            "textures", texture.getPath() + ".png")));
            display.icon().item().unwrapKey().ifPresent(key -> cache.item(id, "display.icon.id", key.identifier()));
        });
        value.criteria().forEach((name, criterion) -> {
            var field = "criteria." + name + ".conditions.";
            if (criterion.triggerInstance() instanceof net.minecraft.advancements.triggers.RecipeCraftedTrigger.TriggerInstance crafted)
                crafted.recipes().forEach(holder -> holder.unwrapKey().ifPresent(key -> cache.file(id, field + "recipes", recipe(key.identifier()))));
            if (criterion.triggerInstance() instanceof net.minecraft.advancements.triggers.InventoryChangeTrigger.TriggerInstance inventory)
                inventory.items().forEach(item -> item.items().ifPresent(items -> items.forEach(holder ->
                        holder.unwrapKey().ifPresent(key -> cache.item(id, field + "items", key.identifier())))));
        });
    }

    private static Path recipe(Identifier id) {
        return Path.of("data", id.getNamespace(), "recipe", id.getPath() + ".json");
    }

    private static void validateLootTables(HolderLookup.Provider provider) {
        provider.lookup(Registries.LOOT_TABLE).ifPresent(registry -> {
            var tables = new LinkedHashMap<Identifier, LootTable>();
            registry.listElements().forEach(holder -> tables.put(holder.key().identifier(), holder.value()));
            var validation = new ValidationContext(LootContextParamSets.ALL_PARAMS, provider, tables);
            tables.forEach((id, table) -> table.validate(validation.enterElement(
                    "{" + id + "}", ResourceKey.create(Registries.LOOT_TABLE, id))));
            if (validation.hasErrors()) throw new IllegalStateException("Loot table validation failed: " + validation.getReport());
        });
    }

    private static void validateReferences(CachedOutput cache, Identifier id, LootTable table) {
        for (int i = 0; i < table.getPools().size(); i++) {
            var pool = table.getPools().get(i);
            String prefix = "pools[" + i + "].";
            for (int j = 0; j < pool.getEntries().size(); j++) {
                validateEntry(cache, id, prefix + "entries[" + j + "]", pool.getEntries().get(j));
            }
        }
    }

    private static void validateEntry(CachedOutput cache, Identifier id, String path, LootPoolEntryContainer entry) {
        if (entry instanceof LootItem item) {
            cache.item(id, path + ".name", item.itemId());
        } else if (entry instanceof NestedLootTable nested) {
            nested.contents().ifLeft(key -> {
                var target = key.identifier();
                cache.file(id, path + ".value", Path.of("data", target.getNamespace(), "loot_table", target.getPath() + ".json"));
            }).ifRight(inline -> validateReferences(cache, id, inline));
        } else if (entry instanceof CompositeEntryBase composite) {
            var children = composite.getChildren();
            for (int i = 0; i < children.size(); i++) {
                validateEntry(cache, id, path + ".children[" + i + "]", children.get(i));
            }
        }
    }

    private record Entry<T>(ResourceKey<Registry<T>> key, Codec<T> codec) {}

    private <T> void write(Entry<T> entry, HolderLookup.Provider provider, RegistryOps<com.google.gson.JsonElement> ops, CachedOutput sink, List<CompletableFuture<?>> tasks) {
        var optional = provider.lookup(entry.key);
        if (optional.isEmpty()) return;
        var registry = optional.get();
        var id = entry.key.identifier();
        String path = (id.getNamespace().equals("minecraft") ? "" : id.getNamespace() + "/") + id.getPath();
        var files = output.createPathProvider(PackOutput.Target.DATA_PACK, path);
        for (var holder : registry.listElements().toList()) {
            var name = holder.key().identifier();
            if (!namespaces.contains(name.getNamespace())) continue;
            var entryKey = ResourceKey.create(entry.key, name);
            if (onlyKeys != null && !onlyKeys.contains(entryKey)) continue;
            var json = entry.codec.encodeStart(ops, holder.value())
                    .getOrThrow(error -> new IllegalArgumentException(entry.key + " [" + name + "]: " + error));
            var guards = conditions.getOrDefault(entryKey, List.of());
            var tracked = sink.withConditions(guards);
            if (holder.value() instanceof Advancement advancement) {
                validateAdvancement(tracked, name, advancement);
            } else if (holder.value() instanceof LootTable table) {
                validateReferences(tracked, name, table);
            } else if (holder.value() instanceof NormalCraftingRecipe recipe) {
                var slots = recipe.slots();
                for (int i = 0; i < slots.length; i++) {
                    if (slots[i] != null) ingredient(tracked, name, "ingredients[" + i + "]", slots[i]);
                }
            } else if (holder.value() instanceof SmeltingRecipe recipe) {
                ingredient(tracked, name, "ingredient", recipe.input());
            }
            switch (id.toString()) {
                case "minecraft:dimension" -> dimension(tracked, name, json.getAsJsonObject());
                case "minecraft:dimension_type" -> dimensionType(tracked, name, json.getAsJsonObject());
                case "minecraft:timeline" -> timeline(tracked, name, json.getAsJsonObject());
            }
            tasks.add(DataProvider.saveStable(sink, json, files.json(name), guards));
        }
    }

    // RegistrySetBuilder resolves entries, but tag contents are deliberately unavailable during bootstrap.
    private static void ingredient(CachedOutput sink, Identifier owner, String field, Ingredient ingredient) {
        var items = ingredient.getCustomIngredient() instanceof DataComponentIngredient components
                ? components.itemSet() : ingredient.isCustom() ? null : ingredient.getValues();
        if (items != null) items.unwrapKey().ifPresent(tag ->
                sink.registry(owner, field, "item", tag.location(), true, false));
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
        var generator = stem.getAsJsonObject("generator");
        String genType = Identifier.parse(generator.get("type").getAsString()).toString();
        if (genType.equals("minecraft:flat")) {
            var settings = generator.getAsJsonObject("settings");
            if (settings.has("biome")) reference(sink, owner, "$.generator.settings.biome", "worldgen/biome", settings.get("biome"));
            if (settings.has("structure_overrides")) for (var set : settings.getAsJsonArray("structure_overrides"))
                reference(sink, owner, "$.generator.settings.structure_overrides", "worldgen/structure_set", set);
            return;
        }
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
            } else if (timelines.isJsonPrimitive() && timelines.getAsString().startsWith("#")) {
                var id = Identifier.parse(timelines.getAsString().substring(1));
                sink.file(owner, "$.timelines", Path.of("data", id.getNamespace(), "tags", "timeline", id.getPath() + ".json"));
            } else {
                reference(sink, owner, "$.timelines", "timeline", timelines);
            }
        }
    }

    private static void timeline(CachedOutput sink, Identifier owner, JsonObject timeline) {
        reference(sink, owner, "$.clock", "world_clock", timeline.get("clock"));
    }
}
