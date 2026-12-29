package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Strongly-typed bidirectional Codec data model for placement modifiers. */
public sealed interface PlacementModifierData {
    record HeightRange(HeightProviderData height) implements PlacementModifierData {
        public HeightRange { Objects.requireNonNull(height, "height"); }
    }
    record BlockPredicateFilter(BlockPredicateData predicate) implements PlacementModifierData {
        public BlockPredicateFilter { Objects.requireNonNull(predicate, "predicate"); }
    }
    record RandomChance(float chance) implements PlacementModifierData {}
    record Count(int count) implements PlacementModifierData {}
    record InSquare() implements PlacementModifierData {}
    record RarityFilter(int chance) implements PlacementModifierData {}
    record Offset(int x, int y, int z) implements PlacementModifierData {}
    record OffsetSpread(int xzSpread, int ySpread) implements PlacementModifierData {}
    record Biome() implements PlacementModifierData {}
    record HeightmapFilter(Heightmap.Types heightmap) implements PlacementModifierData {
        public HeightmapFilter { Objects.requireNonNull(heightmap, "heightmap"); }
    }
    record EnvironmentScan(String directionOfSearch, BlockPredicateData targetCondition,
                           Optional<BlockPredicateData> allowedSearchCondition, int maxSteps) implements PlacementModifierData {
        public EnvironmentScan {
            if (!directionOfSearch.equals("up") && !directionOfSearch.equals("down"))
                throw new IllegalArgumentException("Invalid direction_of_search " + directionOfSearch);
            Objects.requireNonNull(targetCondition, "targetCondition");
            Objects.requireNonNull(allowedSearchCondition, "allowedSearchCondition");
        }
    }
    record SurfaceWaterDepthFilter(int maxWaterDepth) implements PlacementModifierData {}
    record SurfaceRelativeThresholdFilter(Heightmap.Types heightmap,
                                          Optional<Integer> minInclusive,
                                          Optional<Integer> maxInclusive) implements PlacementModifierData {
        public SurfaceRelativeThresholdFilter {
            Objects.requireNonNull(heightmap, "heightmap");
            Objects.requireNonNull(minInclusive, "minInclusive");
            Objects.requireNonNull(maxInclusive, "maxInclusive");
        }
    }
    record CountOnEveryLayer(int count) implements PlacementModifierData {}
    record NoiseBasedCount(int noiseToCountRatio, double noiseFactor, double noiseOffset) implements PlacementModifierData {}
    record NoiseThresholdCount(double noiseLevel, int belowNoise, int aboveNoise) implements PlacementModifierData {}
    record FixedPlacement(List<Feature.Pos> positions) implements PlacementModifierData {
        public FixedPlacement { positions = List.copyOf(positions); }
    }
    record Custom(Identifier type, JsonObject raw) implements PlacementModifierData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<PlacementModifierData> CODEC = Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json)));

    private static DataResult<PlacementModifierData> decode(JsonObject o) {
        try {
            var id = Identifier.parse(o.get("type").getAsString());
            return DataResult.success(switch (id.toString()) {
                case "minecraft:height_range" -> new HeightRange(
                        HeightProviderData.CODEC.parse(JsonOps.INSTANCE, o.get("height")).getOrThrow(IllegalArgumentException::new));
                case "minecraft:block_predicate_filter" -> new BlockPredicateFilter(
                        BlockPredicateData.CODEC.parse(JsonOps.INSTANCE, o.get(o.has("predicate") ? "predicate" : "state"))
                                .getOrThrow(IllegalArgumentException::new));
                case "minecraft:random_chance" -> new RandomChance(o.get("chance").getAsFloat());
                case "minecraft:count" -> new Count(o.get("count").getAsInt());
                case "minecraft:in_square" -> new InSquare();
                case "minecraft:rarity_filter" -> new RarityFilter(o.get("chance").getAsInt());
                case "fish:offset" -> new Offset(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
                case "minecraft:offset" -> o.has("xz_spread") || o.has("y_spread")
                        ? new OffsetSpread(o.has("xz_spread") ? o.get("xz_spread").getAsInt() : 0,
                                o.has("y_spread") ? o.get("y_spread").getAsInt() : 0)
                        : new Offset(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
                case "minecraft:biome" -> new Biome();
                case "minecraft:heightmap" -> new HeightmapFilter(Heightmap.Types.fromName(o.get("heightmap").getAsString()));
                case "minecraft:environment_scan" -> new EnvironmentScan(
                        o.get("direction_of_search").getAsString(),
                        BlockPredicateData.CODEC.parse(JsonOps.INSTANCE, o.get("target_condition")).getOrThrow(IllegalArgumentException::new),
                        o.has("allowed_search_condition")
                                ? Optional.of(BlockPredicateData.CODEC.parse(JsonOps.INSTANCE, o.get("allowed_search_condition")).getOrThrow(IllegalArgumentException::new))
                                : Optional.empty(),
                        o.get("max_steps").getAsInt());
                case "minecraft:surface_water_depth_filter" -> new SurfaceWaterDepthFilter(o.get("max_water_depth").getAsInt());
                case "minecraft:surface_relative_threshold_filter" -> new SurfaceRelativeThresholdFilter(
                        Heightmap.Types.fromName(o.get("heightmap").getAsString()),
                        o.has("min_inclusive") ? Optional.of(o.get("min_inclusive").getAsInt()) : Optional.empty(),
                        o.has("max_inclusive") ? Optional.of(o.get("max_inclusive").getAsInt()) : Optional.empty());
                case "minecraft:count_on_every_layer" -> new CountOnEveryLayer(o.get("count").getAsInt());
                case "minecraft:noise_based_count" -> new NoiseBasedCount(
                        o.get("noise_to_count_ratio").getAsInt(),
                        o.get("noise_factor").getAsDouble(),
                        o.has("noise_offset") ? o.get("noise_offset").getAsDouble() : 0.0);
                case "minecraft:noise_threshold_count" -> new NoiseThresholdCount(
                        o.get("noise_level").getAsDouble(), o.get("below_noise").getAsInt(), o.get("above_noise").getAsInt());
                case "minecraft:fixed_placement" -> {
                    var list = new ArrayList<Feature.Pos>();
                    for (var el : o.getAsJsonArray("positions")) {
                        var arr = el.getAsJsonArray();
                        list.add(new Feature.Pos(arr.get(0).getAsInt(), arr.get(1).getAsInt(), arr.get(2).getAsInt()));
                    }
                    yield new FixedPlacement(list);
                }
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<JsonObject> encode(PlacementModifierData value) {
        try {
            return DataResult.success(switch (value) {
                case Custom c -> c.raw();
                case HeightRange h -> {
                    var o = typed("minecraft:height_range");
                    o.add("height", h.height.toJson());
                    yield o;
                }
                case BlockPredicateFilter f -> {
                    var o = typed("minecraft:block_predicate_filter");
                    o.add("predicate", f.predicate.toJson());
                    yield o;
                }
                case RandomChance r -> {
                    var o = typed("minecraft:random_chance");
                    o.addProperty("chance", r.chance);
                    yield o;
                }
                case Count c -> {
                    var o = typed("minecraft:count");
                    o.addProperty("count", c.count);
                    yield o;
                }
                case InSquare ignored -> typed("minecraft:in_square");
                case RarityFilter r -> {
                    var o = typed("minecraft:rarity_filter");
                    o.addProperty("chance", r.chance);
                    yield o;
                }
                case Offset off -> {
                    var o = typed("fish:offset");
                    o.addProperty("x", off.x);
                    o.addProperty("y", off.y);
                    o.addProperty("z", off.z);
                    yield o;
                }
                case OffsetSpread off -> {
                    var o = typed("minecraft:offset");
                    o.addProperty("xz_spread", off.xzSpread);
                    o.addProperty("y_spread", off.ySpread);
                    yield o;
                }
                case Biome ignored -> typed("minecraft:biome");
                case HeightmapFilter hm -> {
                    var o = typed("minecraft:heightmap");
                    o.addProperty("heightmap", hm.heightmap.name());
                    yield o;
                }
                case EnvironmentScan es -> {
                    var o = typed("minecraft:environment_scan");
                    o.addProperty("direction_of_search", es.directionOfSearch);
                    o.add("target_condition", es.targetCondition.toJson());
                    es.allowedSearchCondition.ifPresent(a -> o.add("allowed_search_condition", a.toJson()));
                    o.addProperty("max_steps", es.maxSteps);
                    yield o;
                }
                case SurfaceWaterDepthFilter sw -> {
                    var o = typed("minecraft:surface_water_depth_filter");
                    o.addProperty("max_water_depth", sw.maxWaterDepth);
                    yield o;
                }
                case SurfaceRelativeThresholdFilter sr -> {
                    var o = typed("minecraft:surface_relative_threshold_filter");
                    o.addProperty("heightmap", sr.heightmap.name());
                    sr.minInclusive.ifPresent(v -> o.addProperty("min_inclusive", v));
                    sr.maxInclusive.ifPresent(v -> o.addProperty("max_inclusive", v));
                    yield o;
                }
                case CountOnEveryLayer c -> {
                    var o = typed("minecraft:count_on_every_layer");
                    o.addProperty("count", c.count);
                    yield o;
                }
                case NoiseBasedCount n -> {
                    var o = typed("minecraft:noise_based_count");
                    o.addProperty("noise_to_count_ratio", n.noiseToCountRatio);
                    o.addProperty("noise_factor", n.noiseFactor);
                    o.addProperty("noise_offset", n.noiseOffset);
                    yield o;
                }
                case NoiseThresholdCount n -> {
                    var o = typed("minecraft:noise_threshold_count");
                    o.addProperty("noise_level", n.noiseLevel);
                    o.addProperty("below_noise", n.belowNoise);
                    o.addProperty("above_noise", n.aboveNoise);
                    yield o;
                }
                case FixedPlacement fp -> {
                    var o = typed("minecraft:fixed_placement");
                    var arr = new JsonArray();
                    for (var p : fp.positions) {
                        var pa = new JsonArray();
                        pa.add(p.x()); pa.add(p.y()); pa.add(p.z());
                        arr.add(pa);
                    }
                    o.add("positions", arr);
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

    static HeightRange heightRange(HeightProviderData height) { return new HeightRange(height); }
    static BlockPredicateFilter blockPredicateFilter(BlockPredicateData predicate) { return new BlockPredicateFilter(predicate); }
    static RandomChance randomChance(float chance) { return new RandomChance(chance); }
    static Count count(int count) { return new Count(count); }
    static InSquare inSquare() { return new InSquare(); }
    static RarityFilter rarityFilter(int chance) { return new RarityFilter(chance); }
    static Offset offset(int x, int y, int z) { return new Offset(x, y, z); }
    static OffsetSpread offsetSpread(int xzSpread, int ySpread) { return new OffsetSpread(xzSpread, ySpread); }
    static Biome biome() { return new Biome(); }
    static HeightmapFilter heightmap(Heightmap.Types type) { return new HeightmapFilter(type); }
    static EnvironmentScan environmentScan(String dir, BlockPredicateData target, BlockPredicateData allowed, int maxSteps) {
        return new EnvironmentScan(dir, target, Optional.ofNullable(allowed), maxSteps);
    }
    static SurfaceWaterDepthFilter surfaceWaterDepthFilter(int maxDepth) { return new SurfaceWaterDepthFilter(maxDepth); }
    static SurfaceRelativeThresholdFilter surfaceRelativeThresholdFilter(Heightmap.Types heightmap, Integer min, Integer max) {
        return new SurfaceRelativeThresholdFilter(heightmap, Optional.ofNullable(min), Optional.ofNullable(max));
    }
    static CountOnEveryLayer countOnEveryLayer(int count) { return new CountOnEveryLayer(count); }
    static NoiseBasedCount noiseBasedCount(int ratio, double factor, double offset) { return new NoiseBasedCount(ratio, factor, offset); }
    static NoiseThresholdCount noiseThresholdCount(double level, int below, int above) { return new NoiseThresholdCount(level, below, above); }
    static FixedPlacement fixedPlacement(List<Feature.Pos> positions) { return new FixedPlacement(positions); }
    static FixedPlacement fixedPlacement(Feature.Pos... positions) { return new FixedPlacement(List.of(positions)); }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
