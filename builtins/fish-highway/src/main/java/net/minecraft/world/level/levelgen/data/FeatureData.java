package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.common.collect.ImmutableBiMap;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.resources.Identifier;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.JsonFields.*;

/** Strongly-typed bidirectional Codec data model for configured features. */
public sealed interface FeatureData {
    default Stream<Holder<FeatureData>> getSubFeatures() {
        return Stream.empty();
    }

    non-sealed interface Composite extends FeatureData {
        MapCodec<? extends Composite> codec();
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
                           Holder<PlacedFeature> vegetationFeature, int depth, float extraBottomBlockChance,
                           int verticalRange, float vegetationChance, int xzRadius,
                           float extraEdgeColumnChance) implements Composite {
        public static final MapCodec<VegetationPatch> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("surface").forGetter(VegetationPatch::surface),
                BlockPredicateData.CODEC.fieldOf("replaceable").forGetter(VegetationPatch::replaceable),
                BlockStateProviderData.CODEC.fieldOf("ground_state").forGetter(VegetationPatch::groundState),
                PlacedFeature.CODEC.fieldOf("vegetation_feature").forGetter(VegetationPatch::vegetationFeature),
                Codec.INT.fieldOf("depth").forGetter(VegetationPatch::depth),
                Codec.FLOAT.optionalFieldOf("extra_bottom_block_chance", 0f).forGetter(VegetationPatch::extraBottomBlockChance),
                Codec.INT.fieldOf("vertical_range").forGetter(VegetationPatch::verticalRange),
                Codec.FLOAT.optionalFieldOf("vegetation_chance", 0.5f).forGetter(VegetationPatch::vegetationChance),
                Codec.INT.fieldOf("xz_radius").forGetter(VegetationPatch::xzRadius),
                Codec.FLOAT.optionalFieldOf("extra_edge_column_chance", 0.3f).forGetter(VegetationPatch::extraEdgeColumnChance)
        ).apply(i, VegetationPatch::new));

        @Override public MapCodec<VegetationPatch> codec() { return CODEC; }
        @Override public Stream<Holder<FeatureData>> getSubFeatures() { return vegetationFeature.value().getFeatures(); }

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
    record Custom(Identifier type, JsonObject raw) implements FeatureData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<FeatureData> CODEC = Codec.lazyInitialized(() -> {
        // Keep RegistryOps intact for placed-feature holders, including nested inline definitions.
        var types = ImmutableBiMap.<Identifier, MapCodec<? extends Composite>>builder()
                .put(Identifier.withDefaultNamespace("sequence"), SequenceFeature.CODEC)
                .put(Identifier.withDefaultNamespace("simple_random_selector"), SimpleRandomSelectorFeature.CODEC)
                .put(Identifier.withDefaultNamespace("random_selector"), RandomSelectorFeature.CODEC)
                .put(Identifier.withDefaultNamespace("weighted_random_selector"), WeightedRandomSelectorFeature.CODEC)
                .put(Identifier.withDefaultNamespace("vegetation_patch"), VegetationPatch.CODEC)
                .build();
        Codec<Composite> composite = Identifier.CODEC.partialDispatch("type",
                value -> DataResult.success(types.inverse().get(value.codec())),
                id -> Optional.ofNullable(types.get(id)).map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "Unknown composite feature " + id)));
        Codec<FeatureData> leaf = Codec.PASSTHROUGH.flatXmap(
                dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue(), types.keySet()),
                value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json)));
        return Codec.either(leaf, composite).xmap(e -> e.map(v -> v, v -> v),
                value -> value instanceof Composite c ? Either.right(c) : Either.left(value));
    });

    private static DataResult<FeatureData> decode(JsonElement json, Set<Identifier> composites) {
        try {
            var o = json.getAsJsonObject();
            var id = Identifier.parse(string(o.get("type"), "type"));
            if (composites.contains(id)) return DataResult.error(() -> "Expected placed features for " + id);
            return DataResult.success(switch (id.toString()) {
                case "minecraft:no_op" -> new NoOp();
                case "minecraft:simple_block" -> new SimpleBlock(provider(o.get("state")));
                case "minecraft:replace_single_block" -> new ReplaceSingleBlock(pred(o.get("target")), provider(o.get("state")));
                case "minecraft:ore" -> new Ore(pred(o.get("target")), state(o.get("state")), integer(o, "size"),
                        o.has("discard_chance_on_air_exposure") ? value(o, "discard_chance_on_air_exposure") : 0f,
                        pred(o.get("air")));
                case "minecraft:scattered_ore" -> new ScatteredOre(pred(o.get("target")), state(o.get("state")), integer(o, "size"),
                        o.has("discard_chance_on_air_exposure") ? value(o, "discard_chance_on_air_exposure") : 0f,
                        o.has("air") ? Optional.of(pred(o.get("air"))) : Optional.empty());
                case "minecraft:disk" -> {
                    var rad = o.get("radius");
                    int minR, maxR;
                    if (rad.isJsonPrimitive()) minR = maxR = integer(rad, "radius");
                    else if (rad.isJsonArray()) {
                        var arr = rad.getAsJsonArray();
                        minR = integer(arr.get(0), "radius[0]"); maxR = integer(arr.get(1), "radius[1]");
                    } else {
                        var ro = rad.getAsJsonObject();
                        minR = integer(ro, "min_inclusive"); maxR = integer(ro, "max_inclusive");
                    }
                    yield new Disk(provider(o.get("state_provider")), pred(o.get("target")), minR, maxR, integer(o, "half_height"));
                }
                case "minecraft:block_column" -> {
                    var layers = new ArrayList<ColumnLayer>();
                    for (var el : o.getAsJsonArray("layers")) {
                        var lo = el.getAsJsonObject();
                        layers.add(new ColumnLayer(integer(lo, "height"), provider(lo.get("provider"))));
                    }
                    yield new BlockColumn(layers, string(o.get("direction"), "direction"), pred(o.get("allowed_placement")),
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
                            o.has("crack_chance") ? number(o, "crack_chance") : 0.95,
                            o.has("outer_wall_distance") ? integer(o, "outer_wall_distance") : 5,
                            o.has("distribution_points") ? integer(o, "distribution_points") : 4,
                            o.has("point_offset") ? integer(o, "point_offset") : 1);
                }
                case "minecraft:spring_feature" -> new Spring(state(o.get("state")),
                        !o.has("requires_block_below") || o.get("requires_block_below").getAsBoolean(),
                        o.has("rock_count") ? integer(o, "rock_count") : 4,
                        o.has("hole_count") ? integer(o, "hole_count") : 1,
                        pred(o.get("valid_blocks")));
                case "minecraft:lake" -> new Lake(provider(o.get("fluid")),
                        o.has("barrier") ? Optional.of(provider(o.get("barrier"))) : Optional.empty());
                case "minecraft:template" -> new Template(
                        Identifier.parse(string(o.get("template"), "template")),
                        o.has("processors") ? Optional.of(Identifier.parse(string(o.get("processors"), "processors"))) : Optional.empty(),
                        o.has("rotation") ? string(o.get("rotation"), "rotation") : "random");
                case "minecraft:tree" -> decodeTree(o);
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static void checkType(JsonObject object, String expected) {
        var type = Identifier.parse(string(object.get("type"), "type"));
        if (!type.equals(Identifier.parse(expected))) throw new IllegalArgumentException("Unsupported tree component " + type);
    }

    private static Tree decodeTree(JsonObject o) {
        int base, randA, randB = 0, radius, height = 2;
        if (o.has("trunk_placer")) {
            var tp = o.getAsJsonObject("trunk_placer");
            checkType(tp, "minecraft:straight_trunk_placer");
            base = integer(tp, "base_height");
            randA = integer(tp, "height_rand_a");
            randB = integer(tp, "height_rand_b");
        } else {
            base = integer(o, "min_height");
            randA = integer(o, "extra_height");
        }
        if (o.has("foliage_placer")) {
            var fp = o.getAsJsonObject("foliage_placer");
            checkType(fp, "fish:rounded");
            radius = integer(fp, "radius");
            height = integer(fp, "height");
        } else {
            radius = integer(o, "radius");
        }
        var decorators = new ArrayList<TreeDecorator>();
        if (o.has("decorators")) {
            for (var el : o.getAsJsonArray("decorators")) {
                var d = el.getAsJsonObject();
                checkType(d, "fish:offset_block");
                decorators.add(new TreeDecorator(integer(d, "x"), integer(d, "y"), integer(d, "z"),
                        pred(d.get("predicate")), provider(d.get("state"))));
            }
        }
        return new Tree(base, randA, randB, radius, height, pred(o.get("ground")), pred(o.get("replaceable")),
                provider(o.get(o.has("trunk_provider") ? "trunk_provider" : "trunk")),
                provider(o.get(o.has("foliage_provider") ? "foliage_provider" : "foliage")),
                o.has("roots") ? Optional.of(provider(o.get("roots"))) : Optional.empty(),
                decorators);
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
                case Composite ignored -> throw new IllegalArgumentException("Expected a leaf feature");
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
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
