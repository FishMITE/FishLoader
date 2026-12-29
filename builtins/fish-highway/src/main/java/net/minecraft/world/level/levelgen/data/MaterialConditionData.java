package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.VerticalAnchor;

/** Strongly-typed bidirectional Codec data model for {@code material_condition} (SurfaceRules.ConditionSource). */
public sealed interface MaterialConditionData {
    record Ref(Identifier id) implements MaterialConditionData {
        public Ref { Objects.requireNonNull(id, "id"); }
    }
    record VerticalGradient(Identifier randomName, VerticalAnchor trueAtAndBelow,
                            VerticalAnchor falseAtAndAbove) implements MaterialConditionData {
        public VerticalGradient {
            Objects.requireNonNull(randomName, "randomName");
            Objects.requireNonNull(trueAtAndBelow, "trueAtAndBelow");
            Objects.requireNonNull(falseAtAndAbove, "falseAtAndAbove");
        }
    }
    record Biome(List<Identifier> biomeIs) implements MaterialConditionData {
        public Biome {
            biomeIs = List.copyOf(biomeIs);
            if (biomeIs.isEmpty()) throw new IllegalArgumentException("Empty biome_is");
        }
    }
    record Steep() implements MaterialConditionData {}
    record Dry() implements MaterialConditionData {}
    record Hole() implements MaterialConditionData {}
    record AbovePreliminarySurface() implements MaterialConditionData {}
    record Not(MaterialConditionData invert) implements MaterialConditionData {
        public Not { Objects.requireNonNull(invert, "invert"); }
    }
    record YAbove(VerticalAnchor anchor, int surfaceDepthMultiplier, boolean addStoneDepth) implements MaterialConditionData {
        public YAbove { Objects.requireNonNull(anchor, "anchor"); }
    }
    record Water(int offset, int surfaceDepthMultiplier, boolean addStoneDepth) implements MaterialConditionData {}
    record StoneDepth(int offset, boolean addSurfaceDepth, int secondaryDepthRange,
                      String surfaceType) implements MaterialConditionData {
        public StoneDepth {
            Objects.requireNonNull(surfaceType, "surfaceType");
            if (!surfaceType.equals("floor") && !surfaceType.equals("ceiling"))
                throw new IllegalArgumentException("Invalid surface_type " + surfaceType);
        }
    }
    record NoiseThreshold(Identifier noise, double minThreshold, double maxThreshold,
                          boolean is3d) implements MaterialConditionData {
        public NoiseThreshold { Objects.requireNonNull(noise, "noise"); }
    }
    record Custom(Identifier type, JsonObject raw) implements MaterialConditionData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<MaterialConditionData> CODEC = Codec.lazyInitialized(() -> Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue(), 0),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json))));

    private static DataResult<MaterialConditionData> decode(JsonElement json, int depth) {
        if (depth > 64) return DataResult.error(() -> "Material condition nesting exceeds 64");
        try {
            if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
                return DataResult.success(new Ref(Identifier.parse(json.getAsString())));
            }
            var o = json.getAsJsonObject();
            var id = Identifier.parse(o.get("type").getAsString());
            return DataResult.success(switch (id.toString()) {
                case "minecraft:vertical_gradient" -> new VerticalGradient(
                        Identifier.parse(o.get("random_name").getAsString()),
                        anchor(o, "true_at_and_below"), anchor(o, "false_at_and_above"));
                case "minecraft:biome" -> {
                    var ids = new ArrayList<Identifier>();
                    for (var el : o.getAsJsonArray("biome_is")) ids.add(Identifier.parse(el.getAsString()));
                    yield new Biome(ids);
                }
                case "minecraft:steep" -> new Steep();
                case "fish:dry" -> new Dry();
                case "minecraft:hole" -> new Hole();
                case "minecraft:above_preliminary_surface" -> new AbovePreliminarySurface();
                case "minecraft:not" -> new Not(decode(o.get("invert"), depth + 1).getOrThrow(IllegalArgumentException::new));
                case "minecraft:y_above" -> new YAbove(anchor(o, "anchor"),
                        o.get("surface_depth_multiplier").getAsInt(), o.get("add_stone_depth").getAsBoolean());
                case "minecraft:water" -> new Water(o.get("offset").getAsInt(),
                        o.get("surface_depth_multiplier").getAsInt(), o.get("add_stone_depth").getAsBoolean());
                case "minecraft:stone_depth" -> new StoneDepth(
                        o.get("offset").getAsInt(), o.get("add_surface_depth").getAsBoolean(),
                        o.get("secondary_depth_range").getAsInt(), o.get("surface_type").getAsString());
                case "minecraft:noise_threshold" -> new NoiseThreshold(
                        Identifier.parse(o.get("noise").getAsString()),
                        o.get("min_threshold").getAsDouble(), o.get("max_threshold").getAsDouble(),
                        o.has("is_3d") && o.get("is_3d").getAsBoolean());
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static VerticalAnchor anchor(JsonObject o, String key) {
        return VerticalAnchor.CODEC.parse(JsonOps.INSTANCE, o.get(key)).getOrThrow(IllegalArgumentException::new);
    }

    private static JsonElement encodeAnchor(VerticalAnchor a) {
        return VerticalAnchor.CODEC.encodeStart(JsonOps.INSTANCE, a).getOrThrow(IllegalArgumentException::new);
    }

    private static DataResult<JsonElement> encode(MaterialConditionData value) {
        try {
            return DataResult.success(switch (value) {
                case Ref r -> new JsonPrimitive(r.id.toString());
                case Custom c -> c.raw();
                case VerticalGradient vg -> {
                    var o = typed("minecraft:vertical_gradient");
                    o.addProperty("random_name", vg.randomName.toString());
                    o.add("true_at_and_below", encodeAnchor(vg.trueAtAndBelow));
                    o.add("false_at_and_above", encodeAnchor(vg.falseAtAndAbove));
                    yield o;
                }
                case Biome b -> {
                    var o = typed("minecraft:biome");
                    var arr = new JsonArray();
                    for (var id : b.biomeIs) arr.add(id.toString());
                    o.add("biome_is", arr);
                    yield o;
                }
                case Steep ignored -> typed("minecraft:steep");
                case Dry ignored -> typed("fish:dry");
                case Hole ignored -> typed("minecraft:hole");
                case AbovePreliminarySurface ignored -> typed("minecraft:above_preliminary_surface");
                case Not n -> {
                    var o = typed("minecraft:not");
                    o.add("invert", n.invert.toJson());
                    yield o;
                }
                case YAbove y -> {
                    var o = typed("minecraft:y_above");
                    o.add("anchor", encodeAnchor(y.anchor));
                    o.addProperty("surface_depth_multiplier", y.surfaceDepthMultiplier);
                    o.addProperty("add_stone_depth", y.addStoneDepth);
                    yield o;
                }
                case Water w -> {
                    var o = typed("minecraft:water");
                    o.addProperty("offset", w.offset);
                    o.addProperty("surface_depth_multiplier", w.surfaceDepthMultiplier);
                    o.addProperty("add_stone_depth", w.addStoneDepth);
                    yield o;
                }
                case StoneDepth sd -> {
                    var o = typed("minecraft:stone_depth");
                    o.addProperty("offset", sd.offset);
                    o.addProperty("add_surface_depth", sd.addSurfaceDepth);
                    o.addProperty("secondary_depth_range", sd.secondaryDepthRange);
                    o.addProperty("surface_type", sd.surfaceType);
                    yield o;
                }
                case NoiseThreshold nt -> {
                    var o = typed("minecraft:noise_threshold");
                    o.addProperty("noise", nt.noise.toString());
                    o.addProperty("min_threshold", nt.minThreshold);
                    o.addProperty("max_threshold", nt.maxThreshold);
                    if (nt.is3d) o.addProperty("is_3d", true);
                    yield o;
                }
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static JsonObject typed(String type) {
        var o = new JsonObject();
        o.addProperty("type", type);
        return o;
    }

    default JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    static Ref ref(Identifier id) { return new Ref(id); }
    static VerticalGradient verticalGradient(Identifier randomName, VerticalAnchor trueAtAndBelow, VerticalAnchor falseAtAndAbove) {
        return new VerticalGradient(randomName, trueAtAndBelow, falseAtAndAbove);
    }
    static Biome isBiome(Identifier... biomes) { return new Biome(List.of(biomes)); }
    static Steep steep() { return new Steep(); }
    static Dry dry() { return new Dry(); }
    static Hole hole() { return new Hole(); }
    static AbovePreliminarySurface abovePreliminarySurface() { return new AbovePreliminarySurface(); }
    static Not not(MaterialConditionData invert) { return new Not(invert); }
    static YAbove yStartCheck(VerticalAnchor anchor, int surfaceDepthMultiplier, boolean addStoneDepth) {
        return new YAbove(anchor, surfaceDepthMultiplier, addStoneDepth);
    }
    static Water waterBlockCheck(int offset, int surfaceDepthMultiplier, boolean addStoneDepth) {
        return new Water(offset, surfaceDepthMultiplier, addStoneDepth);
    }
    static StoneDepth stoneDepthCheck(int offset, boolean addSurfaceDepth, int secondaryDepthRange, String surfaceType) {
        return new StoneDepth(offset, addSurfaceDepth, secondaryDepthRange, surfaceType);
    }
    static NoiseThreshold noiseCondition(Identifier noise, double min, double max) {
        return new NoiseThreshold(noise, min, max, false);
    }
    static NoiseThreshold noiseCondition(Identifier noise, double min, double max, boolean is3d) {
        return new NoiseThreshold(noise, min, max, is3d);
    }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
