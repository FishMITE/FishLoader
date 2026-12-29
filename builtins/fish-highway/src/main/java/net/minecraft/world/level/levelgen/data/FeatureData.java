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

/** Strongly-typed bidirectional Codec data model for configured features. */
public sealed interface FeatureData {
    record Ref(Identifier id) implements FeatureData {
        public Ref { Objects.requireNonNull(id, "id"); }
    }
    record NoOp() implements FeatureData {}
    record SimpleBlock(BlockStateProviderData state) implements FeatureData {
        public SimpleBlock { Objects.requireNonNull(state, "state"); }
    }
    record ReplaceSingleBlock(BlockPredicateData target, BlockStateProviderData state) implements FeatureData {
        public ReplaceSingleBlock {
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(state, "state");
        }
    }
    record Ore(BlockPredicateData target, BlockStateData state, int size,
               float discardChanceOnAirExposure, BlockPredicateData air) implements FeatureData {
        public Ore {
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(air, "air");
        }
    }
    record ScatteredOre(BlockPredicateData target, BlockStateData state, int size,
                        float discardChanceOnAirExposure, Optional<BlockPredicateData> air) implements FeatureData {
        public ScatteredOre {
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(air, "air");
        }
    }
    record Disk(BlockStateProviderData stateProvider, BlockPredicateData target,
                int minRadius, int maxRadius, int halfHeight) implements FeatureData {
        public Disk {
            Objects.requireNonNull(stateProvider, "stateProvider");
            Objects.requireNonNull(target, "target");
        }
    }
    record ColumnLayer(int height, BlockStateProviderData provider) {
        public ColumnLayer { Objects.requireNonNull(provider, "provider"); }
    }
    record BlockColumn(List<ColumnLayer> layers, String direction, BlockPredicateData allowedPlacement,
                       boolean prioritizeTip) implements FeatureData {
        public BlockColumn {
            layers = List.copyOf(layers);
            if (!direction.equals("up") && !direction.equals("down"))
                throw new IllegalArgumentException("Invalid block_column direction " + direction);
            Objects.requireNonNull(allowedPlacement, "allowedPlacement");
        }
    }
    record BlockBlob(BlockStateData state, Optional<BlockPredicateData> ground) implements FeatureData {
        public BlockBlob {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(ground, "ground");
        }
    }
    record Geode(BlockStateProviderData fillingProvider, BlockStateProviderData innerLayerProvider,
                 BlockStateProviderData alternateInnerLayerProvider, BlockStateProviderData middleLayerProvider,
                 BlockStateProviderData outerLayerProvider, List<BlockStateData> innerPlacements,
                 Optional<BlockPredicateData> cannotReplace, double crackChance,
                 int outerWallDistance, int distributionPoints, int pointOffset) implements FeatureData {
        public Geode {
            Objects.requireNonNull(fillingProvider, "fillingProvider");
            Objects.requireNonNull(innerLayerProvider, "innerLayerProvider");
            Objects.requireNonNull(alternateInnerLayerProvider, "alternateInnerLayerProvider");
            Objects.requireNonNull(middleLayerProvider, "middleLayerProvider");
            Objects.requireNonNull(outerLayerProvider, "outerLayerProvider");
            innerPlacements = List.copyOf(innerPlacements);
            Objects.requireNonNull(cannotReplace, "cannotReplace");
        }
    }
    record Spring(BlockStateData state, boolean requiresBlockBelow, int rockCount, int holeCount,
                  BlockPredicateData validBlocks) implements FeatureData {
        public Spring {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(validBlocks, "validBlocks");
        }
    }
    record Lake(BlockStateProviderData fluid, Optional<BlockStateProviderData> barrier) implements FeatureData {
        public Lake {
            Objects.requireNonNull(fluid, "fluid");
            Objects.requireNonNull(barrier, "barrier");
        }
    }
    record VegetationPatch(String surface, BlockPredicateData replaceable, BlockStateProviderData groundState,
                           FeatureData vegetationFeature, int depth, float extraBottomBlockChance,
                           int verticalRange, float vegetationChance, int xzRadius,
                           float extraEdgeColumnChance) implements FeatureData {
        public VegetationPatch {
            if (!surface.equals("floor") && !surface.equals("ceiling"))
                throw new IllegalArgumentException("Invalid vegetation_patch surface " + surface);
            Objects.requireNonNull(replaceable, "replaceable");
            Objects.requireNonNull(groundState, "groundState");
            Objects.requireNonNull(vegetationFeature, "vegetationFeature");
        }
    }
    record Template(Identifier template, Optional<Identifier> processors, String rotation) implements FeatureData {
        public Template {
            Objects.requireNonNull(template, "template");
            Objects.requireNonNull(processors, "processors");
            if (!Set.of("random", "none", "clockwise_90", "180", "counterclockwise_90").contains(rotation))
                throw new IllegalArgumentException("Invalid template rotation " + rotation);
        }
    }
    record TreeDecorator(int x, int y, int z, BlockPredicateData predicate, BlockStateProviderData state) {
        public TreeDecorator {
            Objects.requireNonNull(predicate, "predicate");
            Objects.requireNonNull(state, "state");
        }
    }
    record Tree(int baseHeight, int heightRandA, int heightRandB, int foliageRadius, int foliageHeight,
                BlockPredicateData ground, BlockPredicateData replaceable,
                BlockStateProviderData trunkProvider, BlockStateProviderData foliageProvider,
                Optional<BlockStateProviderData> roots, List<TreeDecorator> decorators) implements FeatureData {
        public Tree {
            Objects.requireNonNull(ground, "ground");
            Objects.requireNonNull(replaceable, "replaceable");
            Objects.requireNonNull(trunkProvider, "trunkProvider");
            Objects.requireNonNull(foliageProvider, "foliageProvider");
            Objects.requireNonNull(roots, "roots");
            decorators = List.copyOf(decorators);
        }

        public static TreeBuilder builder(BlockStateProviderData trunk, BlockStateProviderData foliage,
                                          BlockPredicateData ground, BlockPredicateData replaceable) {
            return new TreeBuilder(trunk, foliage, ground, replaceable);
        }
    }
    final class TreeBuilder {
        private final BlockStateProviderData trunk;
        private final BlockStateProviderData foliage;
        private final BlockPredicateData ground;
        private final BlockPredicateData replaceable;
        private int baseHeight = 4, heightRandA = 0, heightRandB = 0;
        private int foliageRadius = 2, foliageHeight = 2;
        private Optional<BlockStateProviderData> roots = Optional.empty();
        private final List<TreeDecorator> decorators = new ArrayList<>();

        private TreeBuilder(BlockStateProviderData trunk, BlockStateProviderData foliage,
                            BlockPredicateData ground, BlockPredicateData replaceable) {
            this.trunk = trunk;
            this.foliage = foliage;
            this.ground = ground;
            this.replaceable = replaceable;
        }
        public TreeBuilder trunk(int baseHeight, int randA, int randB) {
            this.baseHeight = baseHeight; this.heightRandA = randA; this.heightRandB = randB; return this;
        }
        public TreeBuilder foliage(int radius, int height) {
            this.foliageRadius = radius; this.foliageHeight = height; return this;
        }
        public TreeBuilder roots(BlockStateProviderData roots) { this.roots = Optional.of(roots); return this; }
        public TreeBuilder decorator(int x, int y, int z, BlockPredicateData predicate, BlockStateProviderData state) {
            this.decorators.add(new TreeDecorator(x, y, z, predicate, state)); return this;
        }
        public Tree build() {
            return new Tree(baseHeight, heightRandA, heightRandB, foliageRadius, foliageHeight,
                    ground, replaceable, trunk, foliage, roots, decorators);
        }
    }
    record Sequence(List<FeatureData> features) implements FeatureData {
        public Sequence { features = List.copyOf(features); }
    }
    record SimpleRandomSelector(List<FeatureData> features) implements FeatureData {
        public SimpleRandomSelector { features = List.copyOf(features); }
    }
    record WeightedChance(float chance, FeatureData feature) {
        public WeightedChance { Objects.requireNonNull(feature, "feature"); }
    }
    record RandomSelector(List<WeightedChance> features, FeatureData defaultFeature) implements FeatureData {
        public RandomSelector {
            features = List.copyOf(features);
            Objects.requireNonNull(defaultFeature, "defaultFeature");
        }
    }
    record WeightedEntry(int weight, FeatureData data) {
        public WeightedEntry {
            if (weight < 1) throw new IllegalArgumentException("weight must be >= 1");
            Objects.requireNonNull(data, "data");
        }
    }
    record WeightedRandomSelector(List<WeightedEntry> entries) implements FeatureData {
        public WeightedRandomSelector {
            entries = List.copyOf(entries);
            if (entries.isEmpty()) throw new IllegalArgumentException("Empty weighted_random_selector");
        }
    }
    record Custom(Identifier type, JsonObject raw) implements FeatureData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<FeatureData> CODEC = Codec.lazyInitialized(() -> Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue(), 0),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json))));

    private static DataResult<FeatureData> decode(JsonElement json, int depth) {
        if (depth > 64) return DataResult.error(() -> "Feature nesting exceeds 64");
        try {
            if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
                return DataResult.success(new Ref(Identifier.parse(json.getAsString())));
            }
            var o = json.getAsJsonObject();
            var id = Identifier.parse(o.get("type").getAsString());
            return DataResult.success(switch (id.toString()) {
                case "minecraft:no_op" -> new NoOp();
                case "minecraft:simple_block" -> new SimpleBlock(provider(o.get("state")));
                case "minecraft:replace_single_block" -> new ReplaceSingleBlock(pred(o.get("target")), provider(o.get("state")));
                case "minecraft:ore" -> new Ore(pred(o.get("target")), state(o.get("state")), o.get("size").getAsInt(),
                        o.has("discard_chance_on_air_exposure") ? o.get("discard_chance_on_air_exposure").getAsFloat() : 0f,
                        pred(o.get("air")));
                case "minecraft:scattered_ore" -> new ScatteredOre(pred(o.get("target")), state(o.get("state")), o.get("size").getAsInt(),
                        o.has("discard_chance_on_air_exposure") ? o.get("discard_chance_on_air_exposure").getAsFloat() : 0f,
                        o.has("air") ? Optional.of(pred(o.get("air"))) : Optional.empty());
                case "minecraft:disk" -> {
                    var rad = o.get("radius");
                    int minR, maxR;
                    if (rad.isJsonPrimitive()) minR = maxR = rad.getAsInt();
                    else if (rad.isJsonArray()) {
                        var arr = rad.getAsJsonArray();
                        minR = arr.get(0).getAsInt(); maxR = arr.get(1).getAsInt();
                    } else {
                        var ro = rad.getAsJsonObject();
                        minR = ro.get("min_inclusive").getAsInt(); maxR = ro.get("max_inclusive").getAsInt();
                    }
                    yield new Disk(provider(o.get("state_provider")), pred(o.get("target")), minR, maxR, o.get("half_height").getAsInt());
                }
                case "minecraft:block_column" -> {
                    var layers = new ArrayList<ColumnLayer>();
                    for (var el : o.getAsJsonArray("layers")) {
                        var lo = el.getAsJsonObject();
                        layers.add(new ColumnLayer(lo.get("height").getAsInt(), provider(lo.get("provider"))));
                    }
                    yield new BlockColumn(layers, o.get("direction").getAsString(), pred(o.get("allowed_placement")),
                            o.has("prioritize_tip") && o.get("prioritize_tip").getAsBoolean());
                }
                case "minecraft:block_blob" -> new BlockBlob(state(o.get("state")),
                        o.has("ground") ? Optional.of(pred(o.get("ground"))) : Optional.empty());
                case "minecraft:geode" -> {
                    var inner = new ArrayList<BlockStateData>();
                    if (o.has("inner_placements")) for (var el : o.getAsJsonArray("inner_placements")) inner.add(state(el));
                    yield new Geode(provider(o.get("filling_provider")), provider(o.get("inner_layer_provider")),
                            provider(o.get("alternate_inner_layer_provider")), provider(o.get("middle_layer_provider")),
                            provider(o.get("outer_layer_provider")), inner,
                            o.has("cannot_replace") ? Optional.of(pred(o.get("cannot_replace"))) : Optional.empty(),
                            o.has("crack_chance") ? o.get("crack_chance").getAsDouble() : 0.95,
                            o.has("outer_wall_distance") ? o.get("outer_wall_distance").getAsInt() : 5,
                            o.has("distribution_points") ? o.get("distribution_points").getAsInt() : 4,
                            o.has("point_offset") ? o.get("point_offset").getAsInt() : 1);
                }
                case "minecraft:spring_feature" -> new Spring(state(o.get("state")),
                        !o.has("requires_block_below") || o.get("requires_block_below").getAsBoolean(),
                        o.has("rock_count") ? o.get("rock_count").getAsInt() : 4,
                        o.has("hole_count") ? o.get("hole_count").getAsInt() : 1,
                        pred(o.get("valid_blocks")));
                case "minecraft:lake" -> new Lake(provider(o.get("fluid")),
                        o.has("barrier") ? Optional.of(provider(o.get("barrier"))) : Optional.empty());
                case "minecraft:vegetation_patch" -> new VegetationPatch(
                        o.get("surface").getAsString(), pred(o.get("replaceable")), provider(o.get("ground_state")),
                        decode(o.get("vegetation_feature"), depth + 1).getOrThrow(IllegalArgumentException::new),
                        o.get("depth").getAsInt(),
                        o.has("extra_bottom_block_chance") ? o.get("extra_bottom_block_chance").getAsFloat() : 0f,
                        o.get("vertical_range").getAsInt(),
                        o.has("vegetation_chance") ? o.get("vegetation_chance").getAsFloat() : 0.5f,
                        o.get("xz_radius").getAsInt(),
                        o.has("extra_edge_column_chance") ? o.get("extra_edge_column_chance").getAsFloat() : 0.3f);
                case "minecraft:template" -> new Template(
                        Identifier.parse(o.get("template").getAsString()),
                        o.has("processors") ? Optional.of(Identifier.parse(o.get("processors").getAsString())) : Optional.empty(),
                        o.has("rotation") ? o.get("rotation").getAsString() : "random");
                case "minecraft:tree" -> decodeTree(o);
                case "minecraft:sequence" -> new Sequence(decodeList(o.getAsJsonArray("features"), depth + 1));
                case "minecraft:simple_random_selector" -> new SimpleRandomSelector(decodeList(o.getAsJsonArray("features"), depth + 1));
                case "minecraft:random_selector" -> {
                    var list = new ArrayList<WeightedChance>();
                    for (var el : o.getAsJsonArray("features")) {
                        var eo = el.getAsJsonObject();
                        list.add(new WeightedChance(eo.get("chance").getAsFloat(),
                                decode(eo.get("feature"), depth + 1).getOrThrow(IllegalArgumentException::new)));
                    }
                    yield new RandomSelector(list, decode(o.get("default"), depth + 1).getOrThrow(IllegalArgumentException::new));
                }
                case "minecraft:weighted_random_selector" -> {
                    var list = new ArrayList<WeightedEntry>();
                    for (var el : o.getAsJsonArray("entries")) {
                        var eo = el.getAsJsonObject();
                        list.add(new WeightedEntry(eo.get("weight").getAsInt(),
                                decode(eo.get("data"), depth + 1).getOrThrow(IllegalArgumentException::new)));
                    }
                    yield new WeightedRandomSelector(list);
                }
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static Tree decodeTree(JsonObject o) {
        int base, randA, randB = 0, radius, height = 2;
        if (o.has("trunk_placer")) {
            var tp = o.getAsJsonObject("trunk_placer");
            base = tp.get("base_height").getAsInt();
            randA = tp.get("height_rand_a").getAsInt();
            randB = tp.get("height_rand_b").getAsInt();
        } else {
            base = o.get("min_height").getAsInt();
            randA = o.get("extra_height").getAsInt();
        }
        if (o.has("foliage_placer")) {
            var fp = o.getAsJsonObject("foliage_placer");
            radius = fp.get("radius").getAsInt();
            height = fp.get("height").getAsInt();
        } else {
            radius = o.get("radius").getAsInt();
        }
        var decorators = new ArrayList<TreeDecorator>();
        if (o.has("decorators")) {
            for (var el : o.getAsJsonArray("decorators")) {
                var d = el.getAsJsonObject();
                decorators.add(new TreeDecorator(d.get("x").getAsInt(), d.get("y").getAsInt(), d.get("z").getAsInt(),
                        pred(d.get("predicate")), provider(d.get("state"))));
            }
        }
        return new Tree(base, randA, randB, radius, height, pred(o.get("ground")), pred(o.get("replaceable")),
                provider(o.get(o.has("trunk_provider") ? "trunk_provider" : "trunk")),
                provider(o.get(o.has("foliage_provider") ? "foliage_provider" : "foliage")),
                o.has("roots") ? Optional.of(provider(o.get("roots"))) : Optional.empty(),
                decorators);
    }

    private static List<FeatureData> decodeList(JsonArray arr, int depth) {
        var list = new ArrayList<FeatureData>(arr.size());
        for (var el : arr) list.add(decode(el, depth).getOrThrow(IllegalArgumentException::new));
        return list;
    }

    private static BlockStateData state(JsonElement el) {
        return BlockStateData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new);
    }

    private static BlockStateProviderData provider(JsonElement el) {
        return BlockStateProviderData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new);
    }

    private static BlockPredicateData pred(JsonElement el) {
        return BlockPredicateData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new);
    }

    private static DataResult<JsonElement> encode(FeatureData value) {
        try {
            return DataResult.success(switch (value) {
                case Ref r -> new JsonPrimitive(r.id.toString());
                case Custom c -> c.raw();
                case NoOp ignored -> typed("minecraft:no_op");
                case SimpleBlock sb -> {
                    var o = typed("minecraft:simple_block");
                    o.add("state", sb.state.toJson());
                    yield o;
                }
                case ReplaceSingleBlock r -> {
                    var o = typed("minecraft:replace_single_block");
                    o.add("target", r.target.toJson());
                    o.add("state", r.state.toJson());
                    yield o;
                }
                case Ore ore -> {
                    var o = typed("minecraft:ore");
                    o.add("target", ore.target.toJson());
                    o.add("state", ore.state.toJson());
                    o.addProperty("size", ore.size);
                    if (ore.discardChanceOnAirExposure != 0f)
                        o.addProperty("discard_chance_on_air_exposure", ore.discardChanceOnAirExposure);
                    o.add("air", ore.air.toJson());
                    yield o;
                }
                case ScatteredOre ore -> {
                    var o = typed("minecraft:scattered_ore");
                    o.add("target", ore.target.toJson());
                    o.add("state", ore.state.toJson());
                    o.addProperty("size", ore.size);
                    o.addProperty("discard_chance_on_air_exposure", ore.discardChanceOnAirExposure);
                    ore.air.ifPresent(a -> o.add("air", a.toJson()));
                    yield o;
                }
                case Disk d -> {
                    var o = typed("minecraft:disk");
                    o.add("state_provider", d.stateProvider.toJson());
                    o.add("target", d.target.toJson());
                    if (d.minRadius == d.maxRadius) o.addProperty("radius", d.minRadius);
                    else {
                        var ro = new JsonObject();
                        ro.addProperty("min_inclusive", d.minRadius);
                        ro.addProperty("max_inclusive", d.maxRadius);
                        o.add("radius", ro);
                    }
                    o.addProperty("half_height", d.halfHeight);
                    yield o;
                }
                case BlockColumn bc -> {
                    var o = typed("minecraft:block_column");
                    var arr = new JsonArray();
                    for (var l : bc.layers) {
                        var lo = new JsonObject();
                        lo.addProperty("height", l.height);
                        lo.add("provider", l.provider.toJson());
                        arr.add(lo);
                    }
                    o.add("layers", arr);
                    o.addProperty("direction", bc.direction);
                    o.add("allowed_placement", bc.allowedPlacement.toJson());
                    if (bc.prioritizeTip) o.addProperty("prioritize_tip", true);
                    yield o;
                }
                case BlockBlob bb -> {
                    var o = typed("minecraft:block_blob");
                    o.add("state", bb.state.toJson());
                    bb.ground.ifPresent(g -> o.add("ground", g.toJson()));
                    yield o;
                }
                case Geode g -> {
                    var o = typed("minecraft:geode");
                    o.add("filling_provider", g.fillingProvider.toJson());
                    o.add("inner_layer_provider", g.innerLayerProvider.toJson());
                    o.add("alternate_inner_layer_provider", g.alternateInnerLayerProvider.toJson());
                    o.add("middle_layer_provider", g.middleLayerProvider.toJson());
                    o.add("outer_layer_provider", g.outerLayerProvider.toJson());
                    var arr = new JsonArray();
                    for (var s : g.innerPlacements) arr.add(s.toJson());
                    o.add("inner_placements", arr);
                    g.cannotReplace.ifPresent(c -> o.add("cannot_replace", c.toJson()));
                    o.addProperty("crack_chance", g.crackChance);
                    o.addProperty("outer_wall_distance", g.outerWallDistance);
                    o.addProperty("distribution_points", g.distributionPoints);
                    o.addProperty("point_offset", g.pointOffset);
                    yield o;
                }
                case Spring s -> {
                    var o = typed("minecraft:spring_feature");
                    o.add("state", s.state.toJson());
                    o.addProperty("requires_block_below", s.requiresBlockBelow);
                    o.addProperty("rock_count", s.rockCount);
                    o.addProperty("hole_count", s.holeCount);
                    o.add("valid_blocks", s.validBlocks.toJson());
                    yield o;
                }
                case Lake l -> {
                    var o = typed("minecraft:lake");
                    o.add("fluid", l.fluid.toJson());
                    l.barrier.ifPresent(b -> o.add("barrier", b.toJson()));
                    yield o;
                }
                case VegetationPatch v -> {
                    var o = typed("minecraft:vegetation_patch");
                    o.addProperty("surface", v.surface);
                    o.add("replaceable", v.replaceable.toJson());
                    o.add("ground_state", v.groundState.toJson());
                    o.add("vegetation_feature", v.vegetationFeature.toJson());
                    o.addProperty("depth", v.depth);
                    o.addProperty("extra_bottom_block_chance", v.extraBottomBlockChance);
                    o.addProperty("vertical_range", v.verticalRange);
                    o.addProperty("vegetation_chance", v.vegetationChance);
                    o.addProperty("xz_radius", v.xzRadius);
                    o.addProperty("extra_edge_column_chance", v.extraEdgeColumnChance);
                    yield o;
                }
                case Template t -> {
                    var o = typed("minecraft:template");
                    o.addProperty("template", t.template.toString());
                    t.processors.ifPresent(p -> o.addProperty("processors", p.toString()));
                    o.addProperty("rotation", t.rotation);
                    yield o;
                }
                case Tree t -> {
                    var o = typed("minecraft:tree");
                    var tp = typed("minecraft:straight_trunk_placer");
                    tp.addProperty("base_height", t.baseHeight);
                    tp.addProperty("height_rand_a", t.heightRandA);
                    tp.addProperty("height_rand_b", t.heightRandB);
                    o.add("trunk_placer", tp);
                    var fp = typed("fish:rounded");
                    fp.addProperty("radius", t.foliageRadius);
                    fp.addProperty("height", t.foliageHeight);
                    o.add("foliage_placer", fp);
                    o.add("ground", t.ground.toJson());
                    o.add("replaceable", t.replaceable.toJson());
                    o.add("trunk_provider", t.trunkProvider.toJson());
                    o.add("foliage_provider", t.foliageProvider.toJson());
                    t.roots.ifPresent(r -> o.add("roots", r.toJson()));
                    if (!t.decorators.isEmpty()) {
                        var arr = new JsonArray();
                        for (var d : t.decorators) {
                            var deco = typed("fish:offset_block");
                            deco.addProperty("x", d.x);
                            deco.addProperty("y", d.y);
                            deco.addProperty("z", d.z);
                            deco.add("predicate", d.predicate.toJson());
                            deco.add("state", d.state.toJson());
                            arr.add(deco);
                        }
                        o.add("decorators", arr);
                    }
                    yield o;
                }
                case Sequence s -> {
                    var o = typed("minecraft:sequence");
                    o.add("features", encodeList(s.features));
                    yield o;
                }
                case SimpleRandomSelector s -> {
                    var o = typed("minecraft:simple_random_selector");
                    o.add("features", encodeList(s.features));
                    yield o;
                }
                case RandomSelector rs -> {
                    var o = typed("minecraft:random_selector");
                    var arr = new JsonArray();
                    for (var e : rs.features) {
                        var eo = new JsonObject();
                        eo.addProperty("chance", e.chance);
                        eo.add("feature", e.feature.toJson());
                        arr.add(eo);
                    }
                    o.add("features", arr);
                    o.add("default", rs.defaultFeature.toJson());
                    yield o;
                }
                case WeightedRandomSelector wrs -> {
                    var o = typed("minecraft:weighted_random_selector");
                    var arr = new JsonArray();
                    for (var e : wrs.entries) {
                        var eo = new JsonObject();
                        eo.addProperty("weight", e.weight);
                        eo.add("data", e.data.toJson());
                        arr.add(eo);
                    }
                    o.add("entries", arr);
                    yield o;
                }
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static JsonArray encodeList(List<FeatureData> list) {
        var arr = new JsonArray();
        for (var f : list) arr.add(f.toJson());
        return arr;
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
    static NoOp noOp() { return new NoOp(); }
    static SimpleBlock simpleBlock(BlockStateProviderData state) { return new SimpleBlock(state); }
    static SimpleBlock simpleBlock(BlockStateData state) { return new SimpleBlock(BlockStateProviderData.simple(state)); }
    static ReplaceSingleBlock replaceSingleBlock(BlockPredicateData target, BlockStateProviderData state) {
        return new ReplaceSingleBlock(target, state);
    }
    static Ore ore(BlockPredicateData target, BlockStateData state, int size, BlockPredicateData air) {
        return new Ore(target, state, size, 0f, air);
    }
    static Ore ore(BlockPredicateData target, BlockStateData state, int size, float discardChance, BlockPredicateData air) {
        return new Ore(target, state, size, discardChance, air);
    }
    static ScatteredOre scatteredOre(BlockPredicateData target, BlockStateData state, int size, float discardChance) {
        return new ScatteredOre(target, state, size, discardChance, Optional.empty());
    }
    static Disk disk(BlockStateProviderData provider, BlockPredicateData target, int radius, int halfHeight) {
        return new Disk(provider, target, radius, radius, halfHeight);
    }
    static Disk disk(BlockStateProviderData provider, BlockPredicateData target, int minRadius, int maxRadius, int halfHeight) {
        return new Disk(provider, target, minRadius, maxRadius, halfHeight);
    }
    static BlockColumn blockColumn(List<ColumnLayer> layers, String direction, BlockPredicateData allowed, boolean prioritizeTip) {
        return new BlockColumn(layers, direction, allowed, prioritizeTip);
    }
    static BlockBlob blockBlob(BlockStateData state, BlockPredicateData ground) {
        return new BlockBlob(state, Optional.ofNullable(ground));
    }
    static Spring spring(BlockStateData state, boolean requiresBelow, int rockCount, int holeCount, BlockPredicateData validBlocks) {
        return new Spring(state, requiresBelow, rockCount, holeCount, validBlocks);
    }
    static Lake lake(BlockStateProviderData fluid, BlockStateProviderData barrier) {
        return new Lake(fluid, Optional.ofNullable(barrier));
    }
    static Template template(Identifier template, Identifier processors, String rotation) {
        return new Template(template, Optional.ofNullable(processors), rotation);
    }
    static Sequence sequence(FeatureData... features) { return new Sequence(List.of(features)); }
    static SimpleRandomSelector simpleRandomSelector(FeatureData... features) { return new SimpleRandomSelector(List.of(features)); }
    static RandomSelector randomSelector(List<WeightedChance> features, FeatureData defaultFeature) {
        return new RandomSelector(features, defaultFeature);
    }
    static WeightedRandomSelector weightedRandomSelector(List<WeightedEntry> entries) {
        return new WeightedRandomSelector(entries);
    }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
