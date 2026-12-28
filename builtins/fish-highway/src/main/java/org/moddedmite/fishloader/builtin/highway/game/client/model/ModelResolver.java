package org.moddedmite.fishloader.builtin.highway.game.client.model;

import com.google.gson.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** Resolves only face layouts that the R196 icon renderer can represent. */
final class ModelResolver {
    private final Function<Identifier, JsonObject> models;
    private final Map<Identifier, List<Identifier>> cache = new HashMap<>();

    ModelResolver(Function<Identifier, JsonObject> models) { this.models = models; }

    private static void fields(JsonObject json, String... names) {
        if (!Set.of(names).containsAll(json.keySet())) throw new IllegalArgumentException("Unsupported fields " + json.keySet());
    }

    private static String string(JsonObject json, String name) {
        if (!json.has(name) || !json.get(name).isJsonPrimitive() || !json.getAsJsonPrimitive(name).isString())
            throw new IllegalArgumentException("Expected string " + name);
        return json.get(name).getAsString();
    }

    private static Identifier id(String value) {
        var id = Identifier.parse(value);
        for (var part : (id.getNamespace() + "/" + id.getPath()).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("Unsafe path " + value);
        return id;
    }

    List<Identifier> item(JsonObject definition, boolean block) {
        fields(definition, "model");
        var reference = definition.getAsJsonObject("model");
        fields(reference, "model", "type");
        if (!id(string(reference, "type")).equals(Identifier.parse("model")))
            throw new IllegalArgumentException("Unsupported item type");
        return faces(reference, block);
    }

    private List<Identifier> faces(JsonObject reference, boolean block) {
        var model = id(string(reference, "model"));
        var result = cache.computeIfAbsent(model, this::resolve);
        if (result.size() != (block ? 6 : 1)) throw new IllegalArgumentException("Wrong model type " + model);
        return result;
    }

    List<Identifier> resolve(Identifier model) {
        var slots = new HashMap<String,String>();
        var seen = new LinkedHashSet<Identifier>();
        while (true) {
            if (!seen.add(model) || seen.size() > 64) throw new IllegalArgumentException("Invalid parent chain " + seen);
            var layout = switch (model.toString()) {
                case "minecraft:block/cube" -> List.of("down","up","north","south","west","east");
                case "minecraft:block/cube_bottom_top" -> List.of("bottom","top","side","side","side","side");
                case "minecraft:block/cube_all" -> Collections.nCopies(6, "all");
                case "minecraft:block/orientable" -> List.of("top","top","front","side","side","side");
                case "minecraft:item/generated", "minecraft:item/handheld" -> List.of("layer0");
                default -> null;
            };
            if (layout != null) {
                if (layout.size() == 1 && slots.keySet().stream().anyMatch(k -> k.matches("layer[1-9][0-9]*")))
                    throw new IllegalArgumentException("Unsupported additional layers");
                return layout.stream().map(key -> texture(slots, key)).toList();
            }
            var json = Objects.requireNonNull(models.apply(model), "Missing model " + model);
            if (json.has("loader")) return List.copyOf(net.neoforged.neoforge.client.event.ModelEvent
                    .loader(id(string(json, "loader"))).textures(json));
            fields(json, "parent", "textures");
            if (json.has("textures")) {
                var textures = json.getAsJsonObject("textures");
                for (var key : textures.keySet()) slots.putIfAbsent(key, string(textures, key));
            }
            model = id(string(json, "parent"));
        }
    }

    private static Identifier texture(Map<String,String> slots, String key) {
        var seen = new HashSet<String>();
        while (seen.add(key)) {
            var value = slots.get(key);
            if (value == null) throw new IllegalArgumentException("Missing texture #" + key);
            if (!value.startsWith("#")) return id(value);
            key = value.substring(1);
        }
        throw new IllegalArgumentException("Texture cycle #" + key);
    }

    List<List<Identifier>> variants(JsonObject state, List<Map<String,String>> states) {
        fields(state, "variants");
        var variants = state.getAsJsonObject("variants");
        var result = new ArrayList<List<Identifier>>(Collections.nCopies(states.size(), null));
        for (var key : variants.keySet()) {
            var selector = new HashMap<String,String>();
            if (!key.isEmpty()) for (String term : key.split(",", -1)) {
                var pair = term.split("=", -1);
                if (pair.length != 2 || selector.put(pair[0], pair[1]) != null)
                    throw new IllegalArgumentException("Invalid selector " + key);
            }
            var variant = variants.getAsJsonObject(key);
            fields(variant, "model", "y");
            var faces = new ArrayList<>(faces(variant, true));
            int turns = switch (variant.has("y") ? variant.get("y").toString() : "0") {
                case "0" -> 0;
                case "90" -> 1;
                case "180" -> 2;
                case "270" -> 3;
                default -> throw new IllegalArgumentException("Invalid y rotation " + key);
            };
            // North, east, south, west in legacy face order.
            for (int i = 0; i < turns; i++) {
                var north = faces.set(2, faces.get(4));
                var east = faces.set(5, north);
                faces.set(4, faces.set(3, east));
            }
            boolean matched = false;
            var rotated = List.copyOf(faces);
            for (int i = 0; i < states.size(); i++) {
                if (!states.get(i).entrySet().containsAll(selector.entrySet())) continue;
                if (result.set(i, rotated) != null) throw new IllegalArgumentException("Overlapping variants " + states.get(i));
                matched = true;
            }
            if (!matched) throw new IllegalArgumentException("Unknown selector " + key);
        }
        int missing = result.indexOf(null);
        if (missing >= 0) throw new IllegalArgumentException("Missing variant " + states.get(missing));
        return List.copyOf(result);
    }
}
