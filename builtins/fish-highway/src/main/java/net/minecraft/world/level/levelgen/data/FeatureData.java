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
import net.minecraft.core.component.predicates.PredicateCodecs;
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
    record Replacement(JsonObject target, BlockStateData state) {
        public Replacement {
            target = target.deepCopy();
            Identifier.parse(string(field(target, "predicate_type"), "predicate_type"));
            Objects.requireNonNull(state);
        }
        @Override public JsonObject target() { return target.deepCopy(); }

        public static Replacement block(Identifier block, BlockStateData state) {
            var test = new JsonObject();
            test.addProperty("predicate_type", "minecraft:block_match");
            test.addProperty("block", block.toString());
            return new Replacement(test, state);
        }
        static final Codec<Replacement> CODEC = PredicateCodecs.record(i -> i.group(
                Codec.PASSTHROUGH.xmap(d -> d.convert(JsonOps.INSTANCE).getValue().getAsJsonObject(),
                        json -> new Dynamic<>(JsonOps.INSTANCE, json)).fieldOf("target").forGetter(Replacement::target),
                BlockStateData.CODEC.fieldOf("state").forGetter(Replacement::state)
        ).apply(i, Replacement::new));
    }

    record Ore(List<Replacement> targets, int size, float discardChanceOnAirExposure, boolean scattered) implements FeatureData {
        public Ore {
            targets = List.copyOf(targets);
            if (size < 0 || size > 64 || !(discardChanceOnAirExposure >= 0 && discardChanceOnAirExposure <= 1))
                throw new IllegalArgumentException("Invalid ore parameters");
        }
        static final Codec<Ore> CODEC = PredicateCodecs.record(i -> i.group(
                Replacement.CODEC.listOf().fieldOf("targets").forGetter(Ore::targets),
                Codec.intRange(0, 64).fieldOf("size").forGetter(Ore::size),
                Codec.floatRange(0, 1).fieldOf("discard_chance_on_air_exposure").forGetter(Ore::discardChanceOnAirExposure),
                Identifier.CODEC.fieldOf("type").forGetter(o -> Identifier.withDefaultNamespace(o.scattered ? "scattered_ore" : "ore"))
        ).apply(i, (targets, size, chance, type) -> new Ore(targets, size, chance, type.getPath().equals("scattered_ore"))));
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
    record TemplateEntry(Identifier id, List<String> rotations) {
        public static final List<String> ROTATIONS = List.of("none", "clockwise_90", "180", "counterclockwise_90");
        public TemplateEntry {
            rotations = List.copyOf(rotations);
            if (rotations.isEmpty() || !ROTATIONS.containsAll(rotations)) throw new IllegalArgumentException("Invalid rotations");
        }
        static final Codec<TemplateEntry> CODEC = PredicateCodecs.record(i -> i.group(
                Identifier.CODEC.fieldOf("id").forGetter(TemplateEntry::id),
                Codec.STRING.listOf().optionalFieldOf("rotations", ROTATIONS).forGetter(TemplateEntry::rotations)
        ).apply(i, TemplateEntry::new));
    }

    record WeightedTemplate(TemplateEntry data, int weight) {
        public WeightedTemplate {
            if (weight < 0) throw new IllegalArgumentException("Negative template weight");
        }
        static final Codec<WeightedTemplate> CODEC = PredicateCodecs.record(i -> i.group(
                TemplateEntry.CODEC.fieldOf("data").forGetter(WeightedTemplate::data),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("weight").forGetter(WeightedTemplate::weight)
        ).apply(i, WeightedTemplate::new));
    }

    record Template(List<WeightedTemplate> templates, Optional<Identifier> processors) implements FeatureData {
        public Template {
            templates = List.copyOf(templates);
            long total = templates.stream().mapToLong(WeightedTemplate::weight).sum();
            if (total < 1 || total > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid total template weight");
        }
        static final Codec<Template> CODEC = PredicateCodecs.record(i -> i.group(
                component("template"),
                WeightedTemplate.CODEC.listOf().fieldOf("templates").forGetter(Template::templates),
                Identifier.CODEC.optionalFieldOf("processors").forGetter(Template::processors)
        ).apply(i, (type, templates, processors) -> new Template(templates, processors)));
    }

    private static <T> RecordCodecBuilder<T, Identifier> component(String path) {
        var id = Identifier.withDefaultNamespace(path);
        return Identifier.CODEC.validate(value -> id.equals(value) ? DataResult.success(value)
                : DataResult.error(() -> "Expected " + id)).fieldOf("type").forGetter(ignored -> id);
    }

    record StraightTrunk(int baseHeight, int heightRandA, int heightRandB) {
        static final Codec<StraightTrunk> CODEC = PredicateCodecs.record(i -> i.group(
                component("straight_trunk_placer"),
                Codec.intRange(0, 32).fieldOf("base_height").forGetter(StraightTrunk::baseHeight),
                Codec.intRange(0, 24).fieldOf("height_rand_a").forGetter(StraightTrunk::heightRandA),
                Codec.intRange(0, 24).fieldOf("height_rand_b").forGetter(StraightTrunk::heightRandB)
        ).apply(i, (type, base, a, b) -> new StraightTrunk(base, a, b)));
    }

    record BlobFoliage(int radius, int offset, int height) {
        static final Codec<BlobFoliage> CODEC = PredicateCodecs.record(i -> i.group(
                component("blob_foliage_placer"),
                Codec.intRange(0, 16).fieldOf("radius").forGetter(BlobFoliage::radius),
                Codec.intRange(0, 16).fieldOf("offset").forGetter(BlobFoliage::offset),
                Codec.intRange(0, 16).fieldOf("height").forGetter(BlobFoliage::height)
        ).apply(i, (type, radius, offset, height) -> new BlobFoliage(radius, offset, height)));
    }

    record TwoLayers(int limit, int lowerSize, int upperSize) {
        static final Codec<TwoLayers> CODEC = PredicateCodecs.record(i -> i.group(
                component("two_layers_feature_size"),
                Codec.intRange(0, 81).optionalFieldOf("limit", 1).forGetter(TwoLayers::limit),
                Codec.intRange(0, 16).optionalFieldOf("lower_size", 0).forGetter(TwoLayers::lowerSize),
                Codec.intRange(0, 16).optionalFieldOf("upper_size", 1).forGetter(TwoLayers::upperSize)
        ).apply(i, (type, limit, lower, upper) -> new TwoLayers(limit, lower, upper)));
    }

    record Tree(BlockStateProviderData trunkProvider, StraightTrunk trunkPlacer,
                BlockStateProviderData foliageProvider, BlobFoliage foliagePlacer,
                TwoLayers minimumSize, boolean ignoreVines, BlockStateProviderData belowTrunkProvider) implements FeatureData {
        static final Codec<Tree> CODEC = PredicateCodecs.record(i -> i.group(
                component("tree"),
                BlockStateProviderData.CODEC.fieldOf("trunk_provider").forGetter(Tree::trunkProvider),
                StraightTrunk.CODEC.fieldOf("trunk_placer").forGetter(Tree::trunkPlacer),
                BlockStateProviderData.CODEC.fieldOf("foliage_provider").forGetter(Tree::foliageProvider),
                BlobFoliage.CODEC.fieldOf("foliage_placer").forGetter(Tree::foliagePlacer),
                TwoLayers.CODEC.fieldOf("minimum_size").forGetter(Tree::minimumSize),
                Codec.PASSTHROUGH.listOf().validate(list -> list.isEmpty() ? DataResult.success(list)
                        : DataResult.error(() -> "Unsupported tree decorators")).fieldOf("decorators").forGetter(t -> List.of()),
                Codec.BOOL.optionalFieldOf("ignore_vines", false).forGetter(Tree::ignoreVines),
                BlockStateProviderData.CODEC.fieldOf("below_trunk_provider").forGetter(Tree::belowTrunkProvider)
        ).apply(i, (type, trunk, tp, foliage, fp, size, decorators, vines, below) -> new Tree(trunk, tp, foliage, fp, size, vines, below)));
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
                case "minecraft:ore", "minecraft:scattered_ore" -> Ore.CODEC.parse(JsonOps.INSTANCE, o).getOrThrow();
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
                case "minecraft:template" -> Template.CODEC.parse(JsonOps.INSTANCE, o).getOrThrow();
                case "minecraft:tree" -> Tree.CODEC.parse(JsonOps.INSTANCE, o).getOrThrow();
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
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
                case Ore ore -> Ore.CODEC.encodeStart(JsonOps.INSTANCE, ore).getOrThrow();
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
                case Template t -> Template.CODEC.encodeStart(JsonOps.INSTANCE, t).getOrThrow();
                case Tree t -> Tree.CODEC.encodeStart(JsonOps.INSTANCE, t).getOrThrow();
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
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
