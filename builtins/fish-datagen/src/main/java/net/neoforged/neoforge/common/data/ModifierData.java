package net.neoforged.neoforge.common.data;

import com.google.gson.*;
import com.mojang.serialization.*;
import java.util.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import org.moddedmite.fishloader.builtin.highway.api.BiomeEdits;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;

/** Server data only. The generator never loads R196 classes or invokes a gameplay modifier. */
public final class ModifierData {
    public static final ResourceKey<Registry<ModifierData>> BIOME =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:biome_modifier"));
    public static final ResourceKey<Registry<ModifierData>> STRUCTURE =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:structure_modifier"));
    public static final Codec<ModifierData> CODEC = Codec.PASSTHROUGH.xmap(
            value -> new ModifierData(value.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()),
            value -> new Dynamic<>(JsonOps.INSTANCE, value.json()));
    private final JsonObject body;

    public ModifierData(JsonObject body) {
        this.body = body.deepCopy();
        this.body.addProperty("type", Identifier.parse(body.get("type").getAsString()).toString());
    }
    public JsonObject json() { return body.deepCopy(); }

    public static <T> ModifierData encode(Identifier type, MapCodec<T> codec, T value) {
        var obj = codec.codec().encodeStart(JsonOps.INSTANCE,value).getOrThrow().getAsJsonObject();
        obj.addProperty("type",type.toString());
        return new ModifierData(obj);
    }

    private static JsonObject rule(String type, String field, String target) {
        var json = new JsonObject();
        json.addProperty("type",type);
        boolean tag = target.startsWith("#");
        var id = Identifier.parse(tag ? target.substring(1) : target);
        json.addProperty(field,(tag ? "#" : "") + id);
        return json;
    }

    public static ModifierData addItem(Identifier item, int count) {
        if (count < 1 || count > 64) throw new IllegalArgumentException("Invalid loot count " + count);
        var json = rule("fish:add_item","item",item.toString());
        json.addProperty("count",count);
        return new ModifierData(json);
    }
    public static ModifierData removeItem(Identifier item) {
        return new ModifierData(rule("fish:remove_item","item",item.toString()));
    }
    public static ModifierData replaceItem(Identifier from, Identifier to) {
        var json = rule("fish:replace_item","item",from.toString());
        json.addProperty("replacement",to.toString());
        return new ModifierData(json);
    }
    public static ModifierData addTable(Identifier table) {
        return new ModifierData(rule("neoforge:add_table","table",table.toString()));
    }
    private ModifierData with(String key, JsonElement value) {
        var next = json();
        next.add(key,value);
        return new ModifierData(next);
    }
    public ModifierData targetTable(Identifier id) { return with("target_table",new JsonPrimitive(id.toString())); }
    public ModifierData entity(Identifier id) { return with("entity",new JsonPrimitive(id.toString())); }
    public ModifierData block(Identifier id) { return with("block",new JsonPrimitive(id.toString())); }
    public ModifierData priority(int value) { return with("priority",new JsonPrimitive(value)); }
    public ModifierData condition(LootDefinition.Condition condition) {
        return with("condition",LootDefinition.Condition.CODEC.encodeStart(JsonOps.INSTANCE,condition).getOrThrow());
    }

    public static ModifierData features(String biome, Identifier feature, String step, boolean add) {
        if (!BiomeEdits.STEPS.contains(step)) throw new IllegalArgumentException("Unknown step " + step);
        var json = rule(add ? "neoforge:add_features" : "neoforge:remove_features","biomes",biome);
        json.addProperty("features",feature.toString());
        json.addProperty(add ? "step" : "steps",step);
        return new ModifierData(json);
    }
    public static ModifierData carvers(String biome, Identifier carver, boolean add) {
        var json = rule(add ? "neoforge:add_carvers" : "neoforge:remove_carvers","biomes",biome);
        json.addProperty("carvers",carver.toString());
        return new ModifierData(json);
    }
    private static String field(ResourceKey<Registry<ModifierData>> registry) {
        if (registry.equals(BIOME)) return "biomes";
        if (registry.equals(STRUCTURE)) return "structures";
        throw new IllegalArgumentException("Unsupported modifier registry " + registry);
    }
    public static ModifierData addSpawn(ResourceKey<Registry<ModifierData>> registry, String target,
                                        Identifier entity, int weight, int min, int max) {
        if (weight < 1 || weight > 1000000 || min < 1 || max < min || max > 128)
            throw new IllegalArgumentException("Invalid spawn " + entity);
        var json = rule("neoforge:add_spawns",field(registry),target);
        var spawn = new JsonObject();
        spawn.addProperty("type",entity.toString());
        spawn.addProperty("weight",weight);
        spawn.addProperty("minCount",min);
        spawn.addProperty("maxCount",max);
        json.add("spawners",spawn);
        return new ModifierData(json);
    }
    public static ModifierData removeSpawn(ResourceKey<Registry<ModifierData>> registry, String target, Identifier entity) {
        var json = rule("neoforge:remove_spawns",field(registry),target);
        json.addProperty("entity_types",entity.toString());
        return new ModifierData(json);
    }
    public static ModifierData clearSpawns(String structure, String... categories) {
        var json = rule("neoforge:clear_spawns","structures",structure);
        var list = new JsonArray();
        for (var category : categories) {
            if (!Set.of("monster","creature","ambient","water_creature").contains(category))
                throw new IllegalArgumentException("Unknown category " + category);
            list.add(category);
        }
        if (!list.isEmpty()) json.add("categories",list);
        return new ModifierData(json);
    }
}
