package org.moddedmite.fishloader.builtin.highway.game.client.model;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.client.renderer.block.dispatch.VariantSelector;
import net.minecraft.client.renderer.block.dispatch.multipart.Condition;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.ModelEvent.Model;

final class ModelResolver {
    private final Function<Identifier, Optional<JsonObject>> models;
    private final Map<Identifier, Optional<JsonObject>> definitions = new HashMap<>();
    private final Map<JsonObject, TextureSlots.Data> textureMaps = new IdentityHashMap<>();
    private int expanded;
    private final Map<Identifier, Model> cache = new HashMap<>();

    final Map<Model,Map<String,Pose>> displays = new IdentityHashMap<>();
    private final Function<Identifier,String> files;
    ModelResolver(Function<Identifier, Optional<JsonObject>> models, Function<Identifier,String> files) {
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
        return validate(Identifier.parse(value));
    }

    private static Identifier validate(Identifier id) {
        for (var part : (id.getNamespace() + "/" + id.getPath()).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("Unsafe path " + id);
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
        return cache.computeIfAbsent(model, key -> load(key, null, List.of(), Set.of()));
    }

    private Model load(Identifier model, JsonObject inline, List<JsonObject> inherited, Set<Identifier> path) {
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

    private Model read(Identifier model, JsonObject inline, List<JsonObject> inherited, Set<Identifier> path,
                       Map<String,Pose> display, List<Pose> roots,JsonObject attrs) {
        var textures = new ArrayList<>(inherited);
        var debugName = model == null ? "inline model in " + path : model.toString();
        var seen = new HashSet<>(path);
        JsonObject geometry = null;
        while (true) {
            if (model != null && (!seen.add(model) || seen.size() > 64)) throw new IllegalArgumentException("Invalid model chain " + seen);
            var json = inline != null ? inline : definitions.computeIfAbsent(model, models).orElse(null);
            if (json == null) {
                if (!model.getNamespace().equals("minecraft")) throw new IllegalArgumentException("Missing model " + model);
                return vanillaParent(model, resolveSlots(textures, debugName), geometry, attrs);
            }
            inline = null;
            Meshes.inherit(attrs,json);
            if (json.has("display")) json.getAsJsonObject("display").entrySet().forEach(e ->
                    display.computeIfAbsent(e.getKey(), k -> Pose.parse(e.getValue().getAsJsonObject(),false)));
            if (json.has("transform") && roots.isEmpty()) roots.add(Pose.parse(json.getAsJsonObject("transform"),true));
            if (json.has("textures")) textures.add(json.getAsJsonObject("textures"));
            if (json.has("loader")) {
                var loader = id(string(json, "loader"));
                if (loader.toString().equals("neoforge:obj")) {
                    var obj=ObjMesh.parse(json,resolveSlots(textures, debugName),files,attrs);
                    for (var key:Meshes.ATTRIBUTES) attrs.remove(key);
                    return obj;
                }
                if (loader.toString().equals("neoforge:conditional")) {
                    var ops = org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles.conditions(true);
                    var conditions = json.get(ConditionalOps.DEFAULT_CONDITIONS_KEY);
                    if (conditions == null || !conditions.isJsonArray()) throw new IllegalArgumentException("Missing conditions");
                    boolean matched = ICondition.conditionsMatched(ops, json);
                    var choice = json.get(matched ? "model" : "fallback");
                    if (choice != null) return choice.isJsonObject() ? load(null,choice.getAsJsonObject(),textures,seen)
                            : load(id(choice.getAsString()),null,textures,seen);
                    if (!matched) return Meshes.empty();
                    var base = json.deepCopy();
                    for (var field : List.of("loader","fallback",ConditionalOps.DEFAULT_CONDITIONS_KEY,"display","transform")) base.remove(field);
                    return load(null,base,textures,seen);
                }
                if (loader.toString().equals("neoforge:composite")) {
                    var parts = new ArrayList<Model>();
                    for (var entry : json.getAsJsonObject("children").entrySet()) {
                        var child = entry.getValue();
                        parts.add(child.isJsonObject() ? load(null, child.getAsJsonObject(), textures, seen)
                                : load(id(child.getAsString()), null, textures, seen));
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
                // Third-party R196 loaders still consume the original, unresolved texture JSON.
                for (var layer : textures.reversed()) layer.entrySet().forEach(e -> bindings.add(e.getKey(), e.getValue().deepCopy()));
                input.add("textures", bindings);
                return ModelEvent.loader(loader).read(input);
            }
            var standard=json.deepCopy();
            Meshes.ATTRIBUTES.forEach(standard::remove);
            fields(standard, "parent", "textures", "elements", "ambientocclusion", "display", "transform", "gui_light");
            if (geometry == null && json.has("elements")) geometry = json;
            if (!json.has("parent") && geometry != null) return elements(geometry, resolveSlots(textures, debugName), attrs);
            model = id(string(json, "parent"));
        }
    }

    private TextureSlots resolveSlots(List<JsonObject> textures, String name) {
        var resolver = new TextureSlots.Resolver();
        for (var layer : textures) resolver.addLast(textureMaps.computeIfAbsent(layer, TextureSlots::parseTextureMap));
        return resolver.resolve(() -> name);
    }

    // Only used when the active pack stack has no definition for an R196 parent.
    private Model vanillaParent(Identifier model, TextureSlots slots, JsonObject geometry, JsonObject attrs) {
        if (geometry == null) {
            var generated = Templates.build(model.getPath(), slots);
            if (generated != null) return generated;
        }
        var layout = switch (model.toString()) {
            case "minecraft:block/cube_column", "minecraft:block/cube_column_horizontal" -> List.of("end","end","side","side","side","side");
            case "minecraft:block/orientable_with_bottom" -> List.of("bottom","top","front","side","side","side");
            case "minecraft:block/cube" -> List.of("down","up","north","south","west","east");
            case "minecraft:block/cube_bottom_top" -> List.of("bottom","top","side","side","side","side");
            case "minecraft:block/cube_all" -> Collections.nCopies(6, "all");
            case "minecraft:block/orientable" -> List.of("top","top","front","side","side","side");
            case "minecraft:builtin/generated", "minecraft:item/generated", "minecraft:item/handheld" -> List.of("layer0");
            default -> null;
        };
        if (layout != null) {
            if (geometry != null) return elements(geometry, slots,attrs);
            if (layout.size() == 1) {
                var layers = new ArrayList<Material>();
                // ItemModelGenerator.LAYERS stops at the first missing slot.
                for (var key : List.of("layer0", "layer1", "layer2", "layer3", "layer4")) {
                    var material = slots.getMaterial(key);
                    if (material == null) break;
                    validate(material.sprite());
                    layers.add(material);
                }
                return layers.isEmpty() ? Meshes.empty() : Meshes.textured(layers, null, true);
            }
            return Meshes.textured(layout.stream().map(key -> texture(slots, key)).toList(), null, false);
        }
        throw new IllegalArgumentException("Missing model " + model);
    }

    private Model elements(JsonObject json, TextureSlots slots,JsonObject attrs) {
        var boxes=json.getAsJsonArray("elements").deepCopy();
        for (var box:boxes) Meshes.inherit(box.getAsJsonObject(),attrs);
        for (var key:Meshes.ATTRIBUTES) attrs.remove(key);
        return Meshes.parse(boxes, key -> key.startsWith("#") ? texture(slots, key) : new Material(id(key)));
    }

    static Material texture(TextureSlots slots, String key) {
        var material = slots.getMaterial(key);
        if (material == null) throw new IllegalArgumentException("Missing texture slot " + key);
        validate(material.sprite());
        return material;
    }

    List<Model> variants(JsonObject state, StateDefinition<Block, BlockState> definition) {
        var states = definition.getPossibleStates();
        fields(state, "variants", "multipart");
        if (!state.has("variants") && !state.has("multipart"))
            throw new IllegalArgumentException("Neither variants nor multipart defined");
        var variants = state.has("variants") ? state.getAsJsonObject("variants") : new JsonObject();
        if (state.has("variants") && variants.size() == 0)
            throw new IllegalArgumentException("Empty variants");
        if (state.has("multipart") && state.getAsJsonArray("multipart").isEmpty())
            throw new IllegalArgumentException("Empty multipart");
        var result = new ArrayList<Model>(Collections.nCopies(states.size(), null));
        for (var key : variants.keySet()) {
            var rotated = choice(variants.get(key), 0);
            try {
                var selector = VariantSelector.predicate(definition, key);
                for (int i = 0; i < states.size(); i++) {
                    if (!selector.test(states.get(i))) continue;
                    if (result.set(i, rotated) != null)
                        throw new IllegalArgumentException("Overlapping variants " + states.get(i));
                }
            } catch (RuntimeException error) {
                System.err.println("[Highway] Ignoring variant " + key + " for " + definition.getOwner() + ": " + error.getMessage());
            }
        }
        if (state.has("multipart")) {
            var fallback = multipart(state, definition);
            for (int i = 0; i < result.size(); i++)
                if (result.get(i) == null) result.set(i, fallback.get(i));
        }
        // Null means this pack did not define that state. Preserve the lower layer.
        return result;
    }

    private List<Model> multipart(JsonObject json, StateDefinition<Block, BlockState> definition) {
        var states = definition.getPossibleStates();
        var parts = new ArrayList<List<Model>>();
        for (int i = 0; i < states.size(); i++) parts.add(new ArrayList<>());
        int salt = 0;
        for (var element : json.getAsJsonArray("multipart")) {
            var part = element.getAsJsonObject();
            fields(part, "when", "apply");
            Predicate<BlockState> test = part.has("when")
                    ? Condition.CODEC.parse(JsonOps.INSTANCE, part.get("when")).getOrThrow().instantiate(definition)
                    : state -> true;
            var model = choice(part.get("apply"),salt++);
            for (int i = 0; i < states.size(); i++) {
                if (test.test(states.get(i))) parts.get(i).add(model);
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
        fields(obj,"model","x","y","z","weight","uvlock");
        if (obj.has("weight") && obj.get("weight").getAsBigDecimal().intValueExact() <= 0)
            throw new IllegalArgumentException("Non-positive weight");
        return Meshes.rotate(faces(obj),Meshes.turns(obj,"x"),Meshes.turns(obj,"y"),Meshes.turns(obj,"z"),
                obj.has("uvlock") && obj.get("uvlock").getAsBoolean());
    }
}
