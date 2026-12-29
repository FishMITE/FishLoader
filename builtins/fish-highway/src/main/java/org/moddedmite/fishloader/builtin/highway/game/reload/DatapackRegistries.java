package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayTags;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.RegistryOps;
import com.mojang.serialization.Codec;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.resources.RegistryValidator;
import net.neoforged.neoforge.registries.RegistryBuilder;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.registries.DataMapLoader;
import net.neoforged.neoforge.registries.NewDatapackRegistryEvent;
import org.moddedmite.fishloader.api.event.ModEvents;

/** Declarations live for the game process. Loaded tables belong to one server snapshot. */
public final class DatapackRegistries {
    public static final DatapackRegistries INSTANCE = new DatapackRegistries();

    private DatapackRegistries() {}

    private final Map<String, Table<?>> tables = new TreeMap<>();
    private final Map<String, String> directories = new TreeMap<>();
    private Thread registering;

    public void collect(List<Registry<?>> registries) {
        for (var path : List.of("tags", "data_maps", "recipe", "advancement", "loot_table", "predicate", "item_modifier",
                "loot_modifiers", "worldgen", "dimension", "dimension_type", "fish/biome_modifier", "fish/structure_modifier"))
            directories.put(path, "built-in loader");
        for (var registry : registries)
            directories.put(DataMapLoader.getFolderLocation(registry.key().identifier()), registry.key().toString());
        registering = Thread.currentThread();
        try {
            add("fish-highway", net.minecraft.core.registries.Registries.WORLD_CLOCK,
                    net.minecraft.world.clock.WorldClock.DIRECT_CODEC, null, true, (registry, errors) -> {}, builder -> {});
            add("fish-highway", net.minecraft.core.registries.Registries.TIMELINE,
                    net.minecraft.world.timeline.Timeline.DIRECT_CODEC, null, true,
                    net.minecraft.world.timeline.Timeline::validateRegistry, builder -> {});
            var enchantments = net.minecraft.world.item.enchantment.EnchantmentDefinition.CODEC;
            add("fish-highway", net.minecraft.core.registries.Registries.ENCHANTMENT_DEFINITION,
                    enchantments, enchantments, true, net.minecraft.world.item.enchantment.EnchantmentDefinition::validate,
                    builder -> {});
            var codec = net.minecraft.world.damagesource.DamageType.CODEC;
            add("fish-highway", net.minecraft.core.registries.Registries.DAMAGE_TYPE, codec, codec, false,
                    (registry, errors) -> net.minecraft.world.damagesource.DamageTypes.builtins().keySet().forEach(key -> {
                        if (registry.getHolder(key).isEmpty()) errors.put(key, new IllegalArgumentException("Missing " + key));
                    }), builder -> {});
            ModEvents.broadcastWithOwner(owner -> new NewDatapackRegistryEvent(this, owner));
        } finally {
            registering = null;
        }
    }

    public <T> void add(String owner, ResourceKey<Registry<T>> key, Codec<T> codec, Codec<T> network, boolean reloadable,
                        RegistryValidator<T> validator, Consumer<RegistryBuilder<T>> configurator) {
        Objects.requireNonNull(key, "Missing registry key");
        if (registering != Thread.currentThread()) throw new IllegalStateException("Datapack registration closed");
        if (!key.equals(ResourceKey.createRegistryKey(key.identifier()))) throw new IllegalArgumentException("Invalid key " + key);
        // Definitions only reference other entries by name. Other synced tables may retain bound holders.
        if (network != null && reloadable && !key.equals(net.minecraft.core.registries.Registries.ENCHANTMENT_DEFINITION))
            throw new IllegalArgumentException("Cannot sync " + key);
        var path = DataMapLoader.getFolderLocation(key.identifier());
        directories.forEach((other, source) -> {
            if ((path + "/").startsWith(other + "/") || (other + "/").startsWith(path + "/"))
                throw new IllegalArgumentException(owner + " " + key + " conflicts with " + source + " at " + other);
        });
        tables.put(path, new Table<>(owner, key, Objects.requireNonNull(codec, "Missing registry codec"), network, reloadable, validator, configurator));
        directories.put(path, owner + " " + key);
    }

    DatapackRegistryReport report(HighwayResourceManager resources, HolderLookup.Provider lookup, DatapackRegistryReport prior) {
        var rows = new TreeMap<String, DatapackRegistryReport.Table>();
        tables.forEach((path, table) -> rows.put(path, DatapackRegistryReport.describe(
                table.key.identifier().toString(), table.owner, table.reloadable, table.network != null,
                lookup.registryOrThrow(table.key).size(), path, resources, prior.tables().get(path))));
        return new DatapackRegistryReport(Collections.unmodifiableMap(rows));
    }

    public boolean contains(ResourceKey<?> key) {
        var table = tables.get(DataMapLoader.getFolderLocation(key.identifier()));
        return table != null && table.key.equals(key);
    }

    public boolean synced(ResourceKey<?> key) {
        return contains(key) && tables.get(DataMapLoader.getFolderLocation(key.identifier())).network != null;
    }

    Set<String> signatures() {
        var names = new TreeSet<String>();
        for (var table : tables.values()) if (table.network != null) {
            var name = "fish-registry/1/" + table.key.identifier();
            if (name.length() > 255) throw new IllegalArgumentException("Registry name too long " + name);
            names.add(name);
        }
        return names;
    }

    HolderLookup.Provider projection(HolderLookup.Provider base, HolderLookup.Provider server) {
        var synced = new ArrayList<Registry<?>>();
        for (var table : tables.values()) if (table.network != null)
            synced.add(server.registryOrThrow(table.key));
        return synced.isEmpty() ? base : HolderLookup.Provider.create(synced.toArray(Registry<?>[]::new)).withFallback(base);
    }

    JsonObject encode(HolderLookup.Provider projection, JsonObject tags) {
        var entries = new JsonObject();
        for (var table : tables.values()) if (table.network != null) {
            var registry = (MappedRegistry<?>) projection.registryOrThrow(table.key);
            var name = table.key.identifier().toString();
            entries.add(name, table.encode(projection));
            tags.add(name, ReloadWire.tags(registry));
        }
        return entries;
    }

    record Remote(HolderLookup.Provider lookup, byte[] digest) {}

    Remote receive(JsonObject entries, JsonObject tags, HolderLookup.Provider base, Remote previous,
                   MappedRegistry.DataMaps<?> storage, MappedRegistry.DataMaps.Batch batch) throws IOException {
        // Only the world-lifetime tables must remain byte-stable across reloads.
        var fixed = new JsonObject();
        for (var table : tables.values()) {
            if (table.network == null) continue;
            var name = table.key.identifier().toString();
            if (!entries.has(name)) throw new IOException("Missing network registry " + name);
            if (!table.reloadable) fixed.add(name, entries.get(name));
        }
        var digest = DataFiles.digest(fixed.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (previous != null && !Arrays.equals(previous.digest, digest))
            throw new IOException("World registry entries changed during session");
        var pending = new ArrayList<Pending<?>>();
        var loaded = new ArrayList<Registry<?>>();
        for (var entry : entries.entrySet()) {
            var id = Identifier.parse(entry.getKey());
            var table = tables.get(DataMapLoader.getFolderLocation(id));
            if (table == null || table.network == null || !table.key.identifier().toString().equals(entry.getKey()))
                throw new IOException("Unsupported network registry " + id);
            if (previous != null && !table.reloadable) loaded.add(previous.lookup.registryOrThrow(table.key));
            else {
                var plan = table.remote(entry.getValue().getAsJsonObject());
                pending.add(plan);
                loaded.add(plan.registry);
            }
        }
        var lookup = HolderLookup.Provider.create(loaded.toArray(Registry<?>[]::new)).withFallback(base);
        var ops = RegistryOps.forLookup(lookup);
        for (var plan : pending) plan.decode(ops, true);
        for (var plan : pending) {
            plan.bind();
            storage.attach(plan.registry);
        }
        for (var registry : loaded)
            ReloadWire.stage((MappedRegistry<?>) registry, tags.getAsJsonObject(registry.key().identifier().toString()), batch);
        return new Remote(lookup, digest);
    }

    HolderLookup.Provider load(HighwayResourceManager resources, ConditionalOps<JsonElement> ops,
                               HolderLookup.Provider previous, MappedRegistry.DataMaps<?> storage,
                               MappedRegistry.DataMaps.Batch batch) throws IOException {
        var base = ops.conditionContext().registries();
        if (tables.isEmpty()) return base;
        var world = layer(resources, ops, false, previous, storage, batch);
        return layer(resources, DataFiles.conditions(world, true), true, null, storage, batch);
    }

    private HolderLookup.Provider layer(HighwayResourceManager resources, ConditionalOps<JsonElement> ops,
                                        boolean reloadable, HolderLookup.Provider previous, MappedRegistry.DataMaps<?> storage,
                               MappedRegistry.DataMaps.Batch batch) throws IOException {
        var base = ops.conditionContext().registries();
        var loaded = new ArrayList<Registry<?>>();
        var pending = new ArrayList<Pending<?>>();
        for (var entry : tables.entrySet()) {
            var table = entry.getValue();
            if (table.reloadable != reloadable) continue;
            if (base.lookupRegistry(table.key).isPresent()) throw new IOException("Duplicate registry " + table.key);
            if (previous != null) {
                loaded.add(previous.registryOrThrow(table.key));
            } else {
                var plan = table.select(entry.getKey(), resources, ops);
                pending.add(plan);
                loaded.add(plan.registry);
            }
        }
        if (loaded.isEmpty()) return base;
        var result = HolderLookup.Provider.create(loaded.toArray(Registry<?>[]::new)).withFallback(base);
        // Conditions see only completed layers. Codecs can also resolve the pending layer's keys.
        var decoding = new ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE, result, ops.conditionContext());
        for (var plan : pending) plan.decode(decoding, false);
        for (var plan : pending) plan.bind();
        var beforeTags = DataFiles.conditions(result, false);
        for (var registry : loaded) {
            var mapped = (MappedRegistry<?>) registry;
            if (previous == null) storage.attach(mapped);
            try {
                HighwayTags.stage(mapped, resources, beforeTags, batch);
            } catch (IOException | RuntimeException failure) {
                if (previous == null) throw failure;
                throw new IOException("World registry " + mapped.key() + " requires reopening the save for entry changes: "
                        + failure.getMessage(), failure);
            }
        }
        var errors = new LinkedHashMap<ResourceKey<?>, Exception>();
        for (var plan : pending) plan.validate(errors);
        if (!errors.isEmpty()) {
            var failure = new IOException("Datapack registry validation failed: " + errors);
            errors.values().forEach(failure::addSuppressed);
            throw failure;
        }
        return result;
    }

    private record Input(String origin, JsonElement body) {}

    private record Table<T>(String owner, ResourceKey<Registry<T>> key, Codec<T> codec, Codec<T> network, boolean reloadable,
                            RegistryValidator<T> validator, Consumer<RegistryBuilder<T>> configurator) {
        JsonObject encode(HolderLookup.Provider lookup) {
            var registry = lookup.registryOrThrow(key);
            var ops = RegistryOps.forLookup(lookup);
            var entries = new JsonObject();
            for (var id : registry.keySet())
                entries.add(id.toString(), network.encodeStart(ops, registry.getValueOrThrow(id))
                        .getOrThrow(message -> new IllegalArgumentException(key + " " + id + ": " + message)));
            return entries;
        }

        Pending<T> remote(JsonObject entries) throws IOException {
            var inputs = new TreeMap<Identifier, Input>();
            for (var entry : entries.entrySet()) {
                var id = Identifier.parse(entry.getKey());
                if (!id.toString().equals(entry.getKey())) throw new IOException("Invalid network entry " + entry.getKey());
                inputs.put(id, new Input("network", entry.getValue()));
            }
            return prepare(inputs);
        }

        Pending<T> select(String path, HighwayResourceManager resources, ConditionalOps<JsonElement> ops) throws IOException {
            var selected = new TreeMap<Identifier, HighwayResourceManager.FileResource>();
            for (var file : resources.list(path)) selected.put(file.id(path), file);
            var inputs = new LinkedHashMap<Identifier, Input>();
            for (var entry : selected.entrySet()) {
                var file = entry.getValue();
                try (var reader = file.reader()) {
                    var json = DataFiles.readJson(reader);
                    var body = json.isJsonObject() ? ops.filter(json) : Optional.of(json);
                    file.recordCondition(body.isPresent());
                    body.ifPresent(value -> inputs.put(entry.getKey(), new Input(file.origin(), value)));
                } catch (IOException | RuntimeException error) {
                    throw invalid(entry.getKey(), file.origin(), error);
                }
            }
            return prepare(inputs);
        }

        Pending<T> prepare(Map<Identifier, Input> inputs) {
            var builder = new RegistryBuilder<T>(key);
            configurator.accept(builder);
            return new Pending<>(this, builder.create(inputs.keySet()), inputs, new LinkedHashMap<>());
        }

        IOException invalid(Identifier id, String origin, Exception error) {
            return new IOException("Invalid " + key.identifier() + " entry " + id + " in " + origin + ": " + error.getMessage(), error);
        }
    }

    private record Pending<T>(Table<T> table, MappedRegistry<T> registry, Map<Identifier, Input> inputs,
                              Map<Identifier, T> values) {
        void decode(com.mojang.serialization.DynamicOps<JsonElement> ops, boolean remote) throws IOException {
            for (var entry : inputs.entrySet()) {
                try {
                    values.put(entry.getKey(), (remote ? table.network : table.codec).parse(ops, entry.getValue().body).getOrThrow());
                } catch (RuntimeException error) {
                    throw table.invalid(entry.getKey(), entry.getValue().origin, error);
                }
            }
        }

        void bind() throws IOException {
            for (var entry : values.entrySet()) {
                var id = entry.getKey();
                try {
                    registry.register(ResourceKey.create(table.key, id), entry.getValue());
                } catch (RuntimeException error) {
                    throw table.invalid(id, inputs.get(id).origin, error);
                }
            }
            registry.freeze();
            registry.bindStartupTags(Map.of());
        }

        void validate(Map<ResourceKey<?>, Exception> errors) {
            try {
                table.validator.validate(registry, errors);
            } catch (RuntimeException error) {
                errors.put(table.key, error);
            }
        }
    }
}
