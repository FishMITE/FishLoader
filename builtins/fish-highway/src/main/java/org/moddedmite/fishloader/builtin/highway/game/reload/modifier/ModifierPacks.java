package org.moddedmite.fishloader.builtin.highway.game.reload.modifier;

import org.moddedmite.fishloader.builtin.highway.game.loot.LootRules;
import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import com.google.gson.*;
import com.mojang.serialization.MapCodec;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.RegisterModifierTypesEvent;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.world.*;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;

public final class ModifierPacks {
    private static final Identifier NONE = Identifier.parse("fish:none");
    private static final Identifier INDEX = Identifier.parse("fish:global_loot_modifiers");
    private static final ModifierPacks INSTANCE = new ModifierPacks();

    private static final class Types<T> {
        final Map<Identifier, MapCodec<? extends T>> codecs = new HashMap<>();
        void register(Identifier id, MapCodec<? extends T> codec) {
            if (codecs.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(codec)) != null)
                throw new IllegalArgumentException("Duplicate modifier type " + id);
        }
    }

    public record Entry<T>(Identifier id, Identifier type, T value, String origin) {}
    record Source(String directory, Identifier id, String origin, boolean filtered, String type,
                  Map<String,List<String>> selectors) {
        static Source of(String directory, Identifier id, String origin, JsonObject json) {
            if (json == null) return new Source(directory,id,origin,true,"",Map.of());
            var selectors = new TreeMap<String,List<String>>();
            for (var key : List.of("biomes","structures","block","entity","target_table","features","carvers",
                    "item","replacement","table","entity_types","step","steps","categories","bounding_box","spawners")) {
                var value = json.get(key);
                if (value == null) continue;
                var fields = new ArrayList<String>();
                for (var element : value.isJsonArray() ? value.getAsJsonArray().asList() : List.of(value)) {
                    if (element.isJsonObject() && key.equals("spawners")) element = element.getAsJsonObject().get("type");
                    if (element != null && element.isJsonPrimitive()) fields.add(element.getAsString());
                }
                selectors.put(key,List.copyOf(fields));
            }
            var type = json.get("type");
            return new Source(directory,id,origin,false,type != null && type.isJsonPrimitive() ? type.getAsString() : "",
                    Collections.unmodifiableMap(selectors));
        }
    }
    public record Snapshot(List<Entry<IGlobalLootModifier>> loot, List<Entry<BiomeModifier>> biomes,
                    List<Entry<StructureModifier>> structures, List<Source> sources) {
        void modifyBiome(Identifier id, BiomeModifier.Builder builder) {
            for (var phase : BiomeModifier.Phase.values())
                for (var entry : biomes) entry.value.modify(id, phase, builder);
        }

        void modifyStructure(Identifier id, StructureModifier.Builder builder) {
            for (var phase : StructureModifier.Phase.values())
                for (var entry : structures) entry.value.modify(id, phase, builder);
        }
    }

    private final Types<IGlobalLootModifier> loot = new Types<>();
    private final Types<BiomeModifier> biomes = new Types<>();
    private final Types<StructureModifier> structures = new Types<>();
    private volatile Snapshot current = new Snapshot(List.of(), List.of(), List.of(), List.of());
    private boolean frozen;

    Snapshot snapshot() { return current; }

    ModifierPacks() {
        LootRules.register(event());
        BiomeModifiers.register(event());
        StructureModifiers.register(event());
    }

    public static void registerTypes() {
        ModEvents.broadcast(INSTANCE::event);
        INSTANCE.frozen = true;
    }

    public static Snapshot prepare(HighwayResourceManager resources, ConditionDiagnostics report) throws IOException {
        return INSTANCE.compile(resources, DataFiles.conditions(true), report);
    }

    private <T> void register(Types<T> types, Identifier id, MapCodec<? extends T> codec) {
        if (frozen) throw new IllegalStateException("Modifier registration closed");
        if (types != loot && NONE.equals(id)) throw new IllegalArgumentException("Reserved type " + id);
        types.register(id, codec);
    }

    RegisterModifierTypesEvent event() {
        var owner = Thread.currentThread();
        return new RegisterModifierTypesEvent(
                (id, codec) -> { checkThread(owner); register(loot, id, codec); },
                (id, codec) -> { checkThread(owner); register(biomes, id, codec); },
                (id, codec) -> { checkThread(owner); register(structures, id, codec); });
    }

    private static void checkThread(Thread owner) {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Off-thread modifier registration");
    }

    private record File(String origin, JsonObject body) {}

    private static Identifier identifier(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected modifier identifier");
        return Identifier.parse(value.getAsString());
    }

    private static final class Index {
        final Set<Identifier> ids = new LinkedHashSet<>();
        String origin;

        void merge(String source, JsonObject json) {
            origin = source;
            if (json.has("replace")) {
                if (!json.getAsJsonPrimitive("replace").isBoolean()) throw new IllegalArgumentException("Invalid replace");
                if (json.get("replace").getAsBoolean()) ids.clear();
            }
            if (!json.has("entries")) throw new IllegalArgumentException("Missing entries");
            for (var element : json.getAsJsonArray("entries")) {
                var id = identifier(element);
                ids.remove(id);
                ids.add(id);
            }
        }
    }

    private static <T> List<Entry<T>> read(String directory, Types<T> types, Index index,
            HighwayResourceManager roots, ConditionalOps<JsonElement> ops, ConditionDiagnostics report,
            List<Source> sources) throws IOException {
        var files = new TreeMap<Identifier, File>();
        roots.layers(directory, (id, origin, body) -> {
            sources.add(Source.of(directory, id, origin, body));
            if (index != null && INDEX.equals(id)) index.merge(origin, body);
            else files.put(id, new File(origin, body));
        }, ops, report, (id, origin) -> {
            sources.add(Source.of(directory, id, origin, null));
            files.put(id, new File(origin, null));
        });
        var result = new ArrayList<Entry<T>>();
        var explicit = index != null && index.origin != null;
        for (var id : explicit ? index.ids : files.keySet()) {
            var file = files.get(id);
            if (file == null) throw new IOException(index.origin + " references missing loot modifier " + id);
            if (file.body == null) continue;
            try {
                var type = identifier(file.body.get("type"));
                if (index == null && NONE.equals(type)) continue;
                var codec = types.codecs.get(type);
                if (codec == null) throw new IllegalArgumentException("Unknown " + directory + " type " + type);
                T value = codec.codec().parse(ops, file.body).getOrThrow();
                if (index != null) LootRules.validateFields(value, codec, file.body);
                result.add(new Entry<>(id, type, value, file.origin));
            } catch (RuntimeException e) {
                throw new IOException(file.origin + " [" + id + "] " + e.getMessage(), e);
            }
        }
        return List.copyOf(result);
    }

    synchronized void load(Map<String, List<Path>> roots, ConditionalOps<JsonElement> ops,
                           ConditionDiagnostics report) throws IOException {
        frozen = true;
        current = compile(HighwayResourceManager.read(roots, List.of(), null), ops, report);
    }

    private Snapshot compile(HighwayResourceManager roots, ConditionalOps<JsonElement> ops,
                             ConditionDiagnostics report) throws IOException {
        var sources = new ArrayList<Source>();
        var index = new Index();
        var drops = read("loot_modifiers", loot, index, roots, ops, report, sources);
        if (index.origin == null) {
            drops = drops.stream().sorted(Comparator.comparingInt(
                    (Entry<IGlobalLootModifier> e) -> e.value.priority()).reversed()).toList();
        }
        var biome = read("fish/biome_modifier", biomes, null, roots, ops, report, sources);
        var structure = read("fish/structure_modifier", structures, null, roots, ops, report, sources);
        return new Snapshot(drops, biome, structure, List.copyOf(sources));
    }
}
