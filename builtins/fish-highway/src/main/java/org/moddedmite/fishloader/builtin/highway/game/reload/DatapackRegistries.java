package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import net.minecraft.server.RegistryLayer;
import net.minecraft.tags.TagLoader;
import net.minecraft.core.registries.Registries;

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
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.common.world.StructureModifier;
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
                "loot_modifiers", "worldgen", "dimension"))
            directories.put(path, "built-in loader");
        for (var registry : registries)
            directories.put(DataMapLoader.getFolderLocation(registry.key().identifier()), registry.key().toString());
        registering = Thread.currentThread();
        try {
            add("fish-highway", net.minecraft.core.registries.Registries.WORLD_CLOCK,
                    net.minecraft.world.clock.WorldClock.DIRECT_CODEC, net.minecraft.world.clock.WorldClock.DIRECT_CODEC, true, (registry, errors) -> {}, builder -> {});
            add("fish-highway", net.minecraft.core.registries.Registries.TIMELINE,
                    net.minecraft.world.timeline.Timeline.DIRECT_CODEC, net.minecraft.world.timeline.Timeline.NETWORK_CODEC, true,
                    net.minecraft.world.timeline.Timeline::validateRegistry, builder -> {});
            // The server resolves fuel at ignition. The menu synchronizes the resulting duration and speed.
            var integers = net.minecraft.world.item.component.CookingFuel.Constant.codec(Codec.INT);
            var floats = net.minecraft.world.item.component.CookingFuel.Constant.codec(Codec.FLOAT);
            add("fish-highway", Registries.CONTEXT_INT_PROVIDER, integers, null, true, (r, errors) -> {}, builder -> {});
            add("fish-highway", Registries.CONTEXT_FLOAT_PROVIDER, floats, null, true, (r, errors) -> {}, builder -> {});
            var enchantments = net.minecraft.world.item.enchantment.EnchantmentDefinition.CODEC;
            add("fish-highway", net.minecraft.core.registries.Registries.ENCHANTMENT,
                    enchantments, enchantments, true, net.minecraft.world.item.enchantment.EnchantmentDefinition::validate,
                    builder -> {});
            var codec = net.minecraft.world.damagesource.DamageType.DIRECT_CODEC;
            add("fish-highway", net.minecraft.core.registries.Registries.DAMAGE_TYPE, codec, codec, false,
                    (registry, errors) -> net.minecraft.world.damagesource.DamageTypes.builtins().keySet().forEach(key -> {
                        if (registry.get(key).isEmpty()) errors.put(key, new IllegalArgumentException("Missing " + key));
                    }), builder -> {});
            // The dimension generator retains its saved generation plan. Server spawn rules use the live entries.
            var biome = net.minecraft.world.level.biome.Biome.DIRECT_CODEC;
            var structure = net.minecraft.world.level.levelgen.structure.Structure.DIRECT_CODEC;
            add("fish-highway", Registries.BLOCK_STATE_PROVIDER,
                    net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider.DIRECT_CODEC,
                    null, true, (r, errors) -> {}, builder -> {});
            add("fish-highway", Registries.FEATURE, net.minecraft.world.level.levelgen.data.FeatureData.CODEC,
                    null, true, (r, errors) -> {}, builder -> {});
            add("fish-highway", Registries.PLACED_FEATURE, net.minecraft.world.level.levelgen.placement.PlacedFeature.DIRECT_CODEC,
                    null, true, (r, errors) -> {}, builder -> {});
            add("fish-highway", Registries.CARVER, net.minecraft.world.level.levelgen.carver.WorldCarver.DIRECT_CODEC,
                    null, true, (r, errors) -> {}, builder -> {});
            add("fish-highway", Registries.DIMENSION_TYPE,
                    net.minecraft.world.level.dimension.DimensionType.DIRECT_CODEC,
                    null, true, (r, errors) -> {}, builder -> {});
            add("fish-highway", Registries.BIOME, biome, net.minecraft.world.level.biome.Biome.NETWORK_CODEC, true, (r, errors) -> {}, builder -> {});
            add("fish-highway", Registries.STRUCTURE, structure, null, true, (r, errors) -> {}, builder -> {});
            new NewDatapackRegistryEvent(this, "fish-highway").reloadableRegistry(
                    NeoForgeRegistries.Keys.BIOME_MODIFIERS, net.neoforged.neoforge.common.world.BiomeModifier.DIRECT_CODEC);
            new NewDatapackRegistryEvent(this, "fish-highway").reloadableRegistry(
                    NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS, StructureModifier.DIRECT_CODEC);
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
        // Timeline holders are safe here because both timelines and clocks are replaced in the same batch.
        if (network != null && reloadable && !key.equals(Registries.BIOME) && !key.equals(Registries.ENCHANTMENT)
                && !key.equals(Registries.WORLD_CLOCK) && !key.equals(Registries.TIMELINE))
            throw new IllegalArgumentException("Cannot sync " + key);
        var path = DataMapLoader.getFolderLocation(key.identifier());
        directories.forEach((other, source) -> {
            if (other.equals("worldgen") && (key.equals(Registries.BLOCK_STATE_PROVIDER) || key.equals(Registries.FEATURE) || key.equals(Registries.PLACED_FEATURE) || key.equals(Registries.CARVER) || key.equals(Registries.BIOME) || key.equals(Registries.STRUCTURE))) return;
            if ((path + "/").startsWith(other + "/") || (other + "/").startsWith(path + "/"))
                throw new IllegalArgumentException(owner + " " + key + " conflicts with " + source + " at " + other);
        });
        tables.put(path, new Table<>(owner, key, Objects.requireNonNull(codec, "Missing registry codec"), network, reloadable, validator, configurator));
        directories.put(path, owner + " " + key);
    }

    HolderLookup.Provider startupRegistries(HighwayResourceManager resources, HolderLookup.Provider base) throws IOException {
        var ops = DataFiles.conditions(base, true);
        var pending = new ArrayList<Pending<?>>();
        for (var key : List.of(Registries.ENCHANTMENT, Registries.BLOCK_STATE_PROVIDER, Registries.FEATURE, Registries.PLACED_FEATURE,
                Registries.CARVER, Registries.BIOME, Registries.STRUCTURE, NeoForgeRegistries.Keys.BIOME_MODIFIERS,
                NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS)) {
            var path = DataMapLoader.getFolderLocation(key.identifier());
            pending.add(tables.get(path).select(path, resources, ops));
        }
        var result = HolderLookup.Provider.create(pending.stream().map(Pending::registry)).withFallback(base);
        decodeLayer(resources, ops, result, pending);
        return result;
    }

    DatapackRegistryReport report(HighwayResourceManager resources, HolderLookup.Provider lookup, DatapackRegistryReport prior) throws IOException {
        var rows = new TreeMap<String, DatapackRegistryReport.Table>();
        for (var entry : tables.entrySet()) {
            var path = entry.getKey();
            var table = entry.getValue();
            rows.put(path, DatapackRegistryReport.describe(table.key.identifier().toString(), table.owner,
                    table.reloadable, table.network != null, lookup.registryOrThrow(table.key).size(),
                    path, resources, prior.tables().get(path)));
        }
        return new DatapackRegistryReport(Collections.unmodifiableMap(rows));
    }

    public boolean contains(ResourceKey<?> key) {
        var table = tables.get(DataMapLoader.getFolderLocation(key.identifier()));
        return table != null && table.key.equals(key);
    }

    @SuppressWarnings("unchecked")
    public <T> Optional<Codec<T>> codec(ResourceKey<? extends Registry<T>> key) {
        var table = tables.get(DataMapLoader.getFolderLocation(key.identifier()));
        return table != null && table.key.equals(key) ? Optional.of((Codec<T>) table.codec) : Optional.empty();
    }

    public boolean reloadable(ResourceKey<?> key) {
        return contains(key) && tables.get(DataMapLoader.getFolderLocation(key.identifier())).reloadable;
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

    JsonObject encode(HolderLookup.Provider projection, Map<ResourceKey<? extends Registry<?>>, net.minecraft.tags.TagNetworkSerialization.NetworkPayload> tags, List<Registry.PendingTags<?>> updates) {
        var entries = new JsonObject();
        for (var table : tables.values()) if (table.network != null) {
            var registry = (MappedRegistry<?>) projection.registryOrThrow(table.key);
            var name = table.key.identifier().toString();
            entries.add(name, table.encode(projection));
            ReloadWire.collect(tags, registry, updates);
        }
        return entries;
    }

    record Remote(HolderLookup.Provider lookup, byte[] digest) {}

    Remote receive(JsonObject entries, Map<ResourceKey<? extends Registry<?>>, net.minecraft.tags.TagNetworkSerialization.NetworkPayload> tags, HolderLookup.Provider base, HolderLookup.Provider pendingBase, Remote previous,
                   MappedRegistry.DataMaps<?> storage, List<Registry.PendingTags<?>> updates) throws IOException {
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
        var ops = RegistryOps.forLookup(HolderLookup.Provider.create(loaded.toArray(Registry<?>[]::new)).withFallback(pendingBase));
        for (var plan : pending) plan.decode(ops, true);
        for (var plan : pending) {
            plan.bind(null);
            storage.attach(plan.registry);
        }
        for (var registry : loaded)
            ReloadWire.stage(registry, tags, updates);
        return new Remote(lookup, digest);
    }

    HolderLookup.Provider load(HighwayResourceManager resources, ConditionalOps<JsonElement> ops,
                               HolderLookup.Provider previous, MappedRegistry.DataMaps<?> storage,
                               List<Registry.PendingTags<?>> updates) throws IOException {
        var base = new RegistryAccess.ImmutableRegistryAccess(((HolderLookup.Provider) ops.conditionContext().registries()).listRegistries()
                .map(r -> (Registry<?>) r).toList()).freeze();
        var layers = new LayeredRegistryAccess<>(List.of(RegistryLayer.values())).replaceFrom(RegistryLayer.STATIC, base);
        for (var key : List.of(RegistryLayer.WORLD, RegistryLayer.RELOADABLE)) {
            var access = layers.getAccessForLoading(key);
            var context = new ReloadConditions(updates, access, ops.conditionContext()::isModLoaded);
            try {
                var view = new ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE, context.registries(), context);
                boolean reloadable = key == RegistryLayer.RELOADABLE;
                var loaded = layer(resources, view, reloadable, reloadable ? null : previous, storage, updates);
                layers = layers.replaceFrom(key, loaded);
            } finally {
                context.clear();
            }
        }
        return layers.compositeAccess();
    }

    private static void decodeLayer(HighwayResourceManager resources, ConditionalOps<JsonElement> ops,
                                    HolderLookup.Provider result, List<Pending<?>> pending) throws IOException {
        if (pending.isEmpty()) return;
        // Nested features can reference placement tags before the placements have been decoded.
        var lookup = new HolderGetter.Provider() {
            @Override public <T> Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                var registry = result.lookup(key);
                if (key.equals(Registries.PLACED_FEATURE) || key.equals(Registries.CARVER))
                    return registry.map(r -> ((WritableRegistry<T>) r).createRegistrationLookup());
                return registry;
            }
        };
        var decoding = new ConditionalOps<>(RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, lookup), ops.conditionContext());
        var modifiers = new ArrayList<Pending<?>>();
        var entries = new ArrayList<Pending<?>>();
        for (var plan : pending) {
            var key = plan.table.key;
            if (key.equals(NeoForgeRegistries.Keys.BIOME_MODIFIERS) || key.equals(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS))
                modifiers.add(plan);
            else entries.add(plan);
        }
        for (var plan : entries) plan.decode(decoding, false);
        for (var plan : entries) plan.bind(resources);
        var bound = new ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE, result, ops.conditionContext());
        for (var plan : modifiers) plan.decode(bound, false);
        for (var plan : modifiers) plan.bind(resources);
    }

    private RegistryAccess.Frozen layer(HighwayResourceManager resources, ConditionalOps<JsonElement> ops,
                                        boolean reloadable, HolderLookup.Provider previous, MappedRegistry.DataMaps<?> storage,
                                        List<Registry.PendingTags<?>> updates) throws IOException {
        var base = (HolderLookup.Provider) ops.conditionContext().registries();
        var loaded = new ArrayList<Registry<?>>();
        var pending = new ArrayList<Pending<?>>();
        for (var entry : tables.entrySet()) {
            var table = entry.getValue();
            if (table.reloadable != reloadable) continue;
            if (base.lookup(table.key).isPresent()) throw new IOException("Duplicate registry " + table.key);
            if (previous != null) {
                loaded.add(previous.registryOrThrow(table.key));
            } else {
                var plan = table.select(entry.getKey(), resources, ops);
                pending.add(plan);
                loaded.add(plan.registry);
            }
        }
        if (loaded.isEmpty()) return RegistryAccess.EMPTY;
        var result = HolderLookup.Provider.create(loaded.toArray(Registry<?>[]::new)).withFallback(base);
        decodeLayer(resources, ops, result, pending);
        for (var registry : loaded) {
            var mapped = (MappedRegistry<?>) registry;
            if (previous == null) storage.attach(mapped);
            try {
                if (previous != null) updates.addAll(TagLoader.loadTagsForExistingRegistries(resources,
                        new RegistryAccess.ImmutableRegistryAccess(List.of(mapped))));
            } catch (RuntimeException failure) {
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
        return new RegistryAccess.ImmutableRegistryAccess(loaded).freeze();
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
            var inputs = new LinkedHashMap<Identifier, Input>();
            for (var file : resources.data().winners(path)) {
                try {
                    file.filter(file.readJson(), ops, null).ifPresent(value ->
                            inputs.put(file.id(), new Input(file.origin(), value)));
                } catch (IOException | RuntimeException error) {
                    throw invalid(file.id(), file.origin(), error);
                }
            }
            if (key.equals(Registries.ENCHANTMENT)) {
                NativeEnchantments.DEFAULTS.forEach((id, json) -> inputs.putIfAbsent(id, new Input("R196", json)));
            }
            return prepare(inputs);
        }

        Pending<T> prepare(Map<Identifier, Input> inputs) {
            var builder = new RegistryBuilder<T>(key);
            configurator.accept(builder);
            builder.sync(network != null);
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

        void bind(HighwayResourceManager resources) throws IOException {
            for (var entry : values.entrySet()) {
                var id = entry.getKey();
                try {
                    registry.register(ResourceKey.create(table.key, id), entry.getValue(), net.minecraft.core.RegistrationInfo.BUILT_IN);
                } catch (RuntimeException error) {
                    throw table.invalid(id, inputs.get(id).origin, error);
                }
            }
            if (resources != null) {
                var lookup = net.minecraft.tags.TagLoader.ElementLookup.fromWritableRegistry(registry);
                registry.bindTags(net.minecraft.tags.TagLoader.loadTagsForRegistry(resources, registry.key(), lookup));
            }
            registry.freeze();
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
