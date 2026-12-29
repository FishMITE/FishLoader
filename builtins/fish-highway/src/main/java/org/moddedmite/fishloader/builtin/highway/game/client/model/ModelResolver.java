package org.moddedmite.fishloader.builtin.highway.game.client.model;

import com.google.gson.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.ModelEvent.Model;

final class ModelResolver {
    private final Function<Identifier, JsonObject> models;
    private int expanded;
    private final Map<Identifier, Model> cache = new HashMap<>();

    final Map<Model,Map<String,Pose>> displays = new IdentityHashMap<>();
    private final Function<Identifier,String> files;
    ModelResolver(Function<Identifier, JsonObject> models, Function<Identifier,String> files) {
        this.models = models;
        this.files = files;
    }

    private static void fields(JsonObject json, String... names) {
        if (!Set.of(names).containsAll(json.keySet())) throw new IllegalArgumentException("Unsupported fields " + json.keySet());
    }

    private static String string(JsonObject json, String name) {
        if (!json.has(name) || !json.get(name).isJsonPrimitive() || !json.getAsJsonPrimitive(name).isString())
            throw new IllegalArgumentException("Expected string " + name);
        return json.get(name).getAsString();
    }

    static Identifier id(String value) {
        var id = Identifier.parse(value);
        for (var part : (id.getNamespace() + "/" + id.getPath()).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("Unsafe path " + value);
        return id;
    }

    private Model faces(JsonObject reference) {
        var model = id(string(reference, "model"));
        var result = resolve(model);
        if (result.geometry() == null && result.textures().size() != 6)
            throw new IllegalArgumentException("Wrong model type " + model);
        return result;
    }

    Model resolve(Identifier model) {
        expanded = 0;
        return cache.computeIfAbsent(model, key -> load(key, null, Map.of(), Set.of()));
    }

    private Model load(Identifier model, JsonObject inline, Map<String,String> inherited, Set<Identifier> path) {
        if (++expanded > 4096) throw new IllegalArgumentException("Too many composite parts");
        var display = new HashMap<String,Pose>();
        var roots = new ArrayList<Pose>();
        var attrs = new JsonObject();
        var result = read(model,inline,inherited,path,display,roots,attrs);
        displays.getOrDefault(result,Map.of()).forEach(display::putIfAbsent);
        if (!attrs.entrySet().isEmpty()) {
            var mesh = result.geometry()==null && result.textures().getFirst().getPath().startsWith("item/")
                    ? Meshes.flat(result.textures().size()) : Meshes.geometry(result);
            result = new Model(result.textures(),Meshes.map(mesh,q -> Meshes.material(q,attrs)));
        }
        for (var root : roots.reversed()) result = root.apply(result);
        if (!display.isEmpty()) {
            result = new Model(result.textures(),result.geometry());
            displays.put(result,Map.copyOf(display));
        }
        return result;
    }

    private Model read(Identifier model, JsonObject inline, Map<String,String> inherited, Set<Identifier> path,
                       Map<String,Pose> display, List<Pose> roots,JsonObject attrs) {
        var slots = new HashMap<>(inherited);
        var seen = new HashSet<>(path);
        JsonObject geometry = null;
        while (true) {
            if (model != null && (!seen.add(model) || seen.size() > 64)) throw new IllegalArgumentException("Invalid model chain " + seen);
            if (model != null && model.getNamespace().equals("minecraft") && geometry == null) {
                var generated = Templates.build(model.getPath(),slots);
                if (generated != null) return generated;
            }
            var layout = switch (model == null ? "" : model.toString()) {
                case "minecraft:block/cube_column", "minecraft:block/cube_column_horizontal" -> List.of("end","end","side","side","side","side");
                case "minecraft:block/orientable_with_bottom" -> List.of("bottom","top","front","side","side","side");
                case "minecraft:block/cube" -> List.of("down","up","north","south","west","east");
                case "minecraft:block/cube_bottom_top" -> List.of("bottom","top","side","side","side","side");
                case "minecraft:block/cube_all" -> Collections.nCopies(6, "all");
                case "minecraft:block/orientable" -> List.of("top","top","front","side","side","side");
                case "minecraft:item/generated", "minecraft:item/handheld" -> List.of("layer0");
                default -> null;
            };
            if (layout != null) {
                if (geometry != null) return elements(geometry, slots,attrs);
                if (layout.size() == 1) {
                    var layers = new ArrayList<Identifier>();
                    long count = slots.keySet().stream().filter(k -> k.matches("layer[0-9]+")).count();
                    for (int i = 0; i < count; i++) layers.add(texture(slots, "layer" + i));
                    return new Model(layers);
                }
                return new Model(layout.stream().map(key -> texture(slots, key)).toList());
            }
            var json = inline != null ? inline : Objects.requireNonNull(models.apply(model), "Missing model " + model);
            inline = null;
            Meshes.inherit(attrs,json);
            if (json.has("display")) json.getAsJsonObject("display").entrySet().forEach(e ->
                    display.computeIfAbsent(e.getKey(), k -> Pose.parse(e.getValue().getAsJsonObject(),false)));
            if (json.has("transform") && roots.isEmpty()) roots.add(Pose.parse(json.getAsJsonObject("transform"),true));
            if (json.has("textures")) {
                var textures = json.getAsJsonObject("textures");
                for (var key : textures.keySet()) slots.putIfAbsent(key, string(textures, key));
            }
            if (json.has("loader")) {
                var loader = id(string(json, "loader"));
                if (loader.toString().equals("neoforge:obj")) {
                    var obj=ObjMesh.parse(json,slots,files,attrs);
                    for (var key:Meshes.ATTRIBUTES) attrs.remove(key);
                    return obj;
                }
                if (loader.toString().equals("neoforge:conditional")) {
                    var ops = org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles.conditions(true);
                    var tests = new JsonObject();
                    var conditions = json.has("neoforge:conditions") ? json.get("neoforge:conditions") : json.get("fish:conditions");
                    if (conditions == null || !conditions.isJsonArray()) throw new IllegalArgumentException("Missing conditions");
                    tests.add("fish:conditions",conditions);
                    boolean matched = net.neoforged.neoforge.common.conditions.ICondition.conditionsMatched(ops,tests);
                    var choice = json.get(matched ? "model" : "fallback");
                    if (choice != null) return choice.isJsonObject() ? load(null,choice.getAsJsonObject(),slots,seen)
                            : load(id(choice.getAsString()),null,slots,seen);
                    if (!matched) return Meshes.empty();
                    var base = json.deepCopy();
                    for (var field : List.of("loader","fallback","neoforge:conditions","fish:conditions","display","transform")) base.remove(field);
                    return load(null,base,slots,seen);
                }
                if (loader.toString().equals("neoforge:composite")) {
                    var parts = new ArrayList<Model>();
                    for (var entry : json.getAsJsonObject("children").entrySet()) {
                        var child = entry.getValue();
                        parts.add(child.isJsonObject() ? load(null, child.getAsJsonObject(), slots, seen)
                                : load(id(child.getAsString()), null, slots, seen));
                    }
                    if (!json.has("item_render_order")) return Meshes.combine(parts);
                    var keys = List.copyOf(json.getAsJsonObject("children").keySet());
                    var order = new ArrayList<Integer>();
                    for (var name : json.getAsJsonArray("item_render_order")) {
                        int index = keys.indexOf(name.getAsString());
                        if (index < 0) throw new IllegalArgumentException("Unknown child " + name);
                        order.add(index);
                    }
                    return Meshes.combine(parts, order);
                }
                var input = json.deepCopy();
                var bindings = new JsonObject();
                slots.forEach(bindings::addProperty);
                input.add("textures", bindings);
                return ModelEvent.loader(loader).read(input);
            }
            var standard=json.deepCopy();
            Meshes.ATTRIBUTES.forEach(standard::remove);
            fields(standard, "parent", "textures", "elements", "ambientocclusion", "display", "transform", "gui_light");
            if (geometry == null && json.has("elements")) geometry = json;
            if (!json.has("parent") && geometry != null) return elements(geometry, slots,attrs);
            model = id(string(json, "parent"));
        }
    }

    private Model elements(JsonObject json, Map<String,String> slots,JsonObject attrs) {
        var boxes=json.getAsJsonArray("elements").deepCopy();
        for (var box:boxes) Meshes.inherit(box.getAsJsonObject(),attrs);
        for (var key:Meshes.ATTRIBUTES) attrs.remove(key);
        return Meshes.parse(boxes, key -> key.startsWith("#") ? texture(slots, key.substring(1)) : id(key));
    }

    static Identifier texture(Map<String,String> slots, String key) {
        var seen = new HashSet<String>();
        while (seen.add(key)) {
            var value = slots.get(key);
            if (value == null) throw new IllegalArgumentException("Missing texture #" + key);
            if (!value.startsWith("#")) return id(value);
            key = value.substring(1);
        }
        throw new IllegalArgumentException("Texture cycle #" + key);
    }

    List<Model> variants(JsonObject state, List<Map<String,String>> states) {
        if (state.has("multipart")) return multipart(state, states);
        fields(state, "variants");
        var variants = state.getAsJsonObject("variants");
        var result = new ArrayList<Model>(Collections.nCopies(states.size(), null));
        for (var key : variants.keySet()) {
            var selector = new HashMap<String,String>();
            if (!key.isEmpty()) for (String term : key.split(",", -1)) {
                var pair = term.split("=", -1);
                if (pair.length != 2 || selector.put(pair[0], pair[1]) != null)
                    throw new IllegalArgumentException("Invalid selector " + key);
            }
            var rotated = choice(variants.get(key),0);
            boolean matched = false;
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

    private List<Model> multipart(JsonObject json, List<Map<String,String>> states) {
        fields(json, "multipart");
        var parts = new ArrayList<List<Model>>();
        for (int i = 0; i < states.size(); i++) parts.add(new ArrayList<>());
        int salt = 0;
        for (var element : json.getAsJsonArray("multipart")) {
            var part = element.getAsJsonObject();
            fields(part, "when", "apply");
            var model = choice(part.get("apply"),salt++);
            for (int i = 0; i < states.size(); i++) {
                if (!part.has("when") || matches(part.getAsJsonObject("when"), states.get(i))) parts.get(i).add(model);
            }
        }
        var combinations = new HashMap<List<Model>, Model>();
        return parts.stream().map(row -> combinations.computeIfAbsent(row, Meshes::combine)).toList();
    }

    private Model choice(JsonElement value, int salt) {
        if (!value.isJsonArray()) return variant(value.getAsJsonObject());
        var parts = new ArrayList<Model>();
        var weights = new ArrayList<Integer>();
        for (var entry : value.getAsJsonArray()) {
            var obj = entry.getAsJsonObject();
            parts.add(variant(obj));
            weights.add(obj.has("weight") ? obj.get("weight").getAsBigDecimal().intValueExact() : 1);
        }
        return Meshes.weighted(parts,weights,salt);
    }

    private Model variant(JsonObject obj) {
        fields(obj,"model","x","y","weight","uvlock");
        if (obj.has("weight") && obj.get("weight").getAsBigDecimal().intValueExact() <= 0)
            throw new IllegalArgumentException("Non-positive weight");
        return Meshes.rotate(faces(obj),Meshes.turns(obj,"x"),Meshes.turns(obj,"y"),
                obj.has("uvlock") && obj.get("uvlock").getAsBoolean());
    }

    private static boolean matches(JsonObject condition, Map<String,String> state) {
        for (var entry : condition.entrySet()) {
            String key = entry.getKey();
            if (key.equals("OR") || key.equals("AND")) {
                boolean any = key.equals("OR"), result = !any;
                for (var child : entry.getValue().getAsJsonArray()) {
                    if (matches(child.getAsJsonObject(), state) == any) {
                        result = any;
                        break;
                    }
                }
                if (!result) return false;
            } else {
                String actual = state.get(key);
                if (actual == null) throw new IllegalArgumentException("Unknown property " + key);
                String test = entry.getValue().getAsString();
                boolean negate = test.startsWith("!");
                if (Arrays.asList(test.substring(negate ? 1 : 0).split("[|]")).contains(actual) == negate) return false;
            }
        }
        return true;
    }
}
