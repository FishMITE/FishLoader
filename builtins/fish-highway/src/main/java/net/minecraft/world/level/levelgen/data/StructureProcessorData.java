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

/** Strongly-typed bidirectional Codec data model for {@code processor_list} entries. */
public sealed interface StructureProcessorData {
    sealed interface RuleTestData {
        record AlwaysTrue() implements RuleTestData {}
        record BlockMatch(BlockStateData block) implements RuleTestData {
            public BlockMatch { Objects.requireNonNull(block, "block"); }
        }
        record BlockStateMatch(BlockStateData blockState) implements RuleTestData {
            public BlockStateMatch { Objects.requireNonNull(blockState, "blockState"); }
        }
        record TagMatch(Identifier tag) implements RuleTestData {
            public TagMatch { Objects.requireNonNull(tag, "tag"); }
        }
        record RandomBlockMatch(BlockStateData block, float probability) implements RuleTestData {
            public RandomBlockMatch { Objects.requireNonNull(block, "block"); }
        }
        record RandomBlockStateMatch(BlockStateData blockState, float probability) implements RuleTestData {
            public RandomBlockStateMatch { Objects.requireNonNull(blockState, "blockState"); }
        }

        Codec<RuleTestData> CODEC = Codec.PASSTHROUGH.flatXmap(
                d -> decodeRuleTest(d.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()),
                v -> encodeRuleTest(v).map(json -> new Dynamic<>(JsonOps.INSTANCE, json)));

        private static DataResult<RuleTestData> decodeRuleTest(JsonObject o) {
            try {
                String type = Identifier.parse(o.get("predicate_type").getAsString()).toString();
                return DataResult.success(switch (type) {
                    case "minecraft:always_true" -> new AlwaysTrue();
                    case "minecraft:block_match" -> new BlockMatch(state(o.get("block")));
                    case "minecraft:blockstate_match" -> new BlockStateMatch(state(o.get("block_state")));
                    case "minecraft:tag_match" -> {
                        String raw = o.get("tag").getAsString();
                        yield new TagMatch(Identifier.parse(raw.startsWith("#") ? raw.substring(1) : raw));
                    }
                    case "minecraft:random_block_match" -> new RandomBlockMatch(state(o.get("block")), o.get("probability").getAsFloat());
                    case "minecraft:random_blockstate_match" -> new RandomBlockStateMatch(state(o.get("block_state")), o.get("probability").getAsFloat());
                    default -> throw new IllegalArgumentException("Unsupported rule test " + type);
                });
            } catch (RuntimeException e) {
                return DataResult.error(e::getMessage);
            }
        }

        private static DataResult<JsonObject> encodeRuleTest(RuleTestData value) {
            try {
                var o = new JsonObject();
                switch (value) {
                    case AlwaysTrue ignored -> o.addProperty("predicate_type", "minecraft:always_true");
                    case BlockMatch bm -> {
                        o.addProperty("predicate_type", "minecraft:block_match");
                        o.add("block", bm.block.toJson());
                    }
                    case BlockStateMatch bsm -> {
                        o.addProperty("predicate_type", "minecraft:blockstate_match");
                        o.add("block_state", bsm.blockState.toJson());
                    }
                    case TagMatch tm -> {
                        o.addProperty("predicate_type", "minecraft:tag_match");
                        o.addProperty("tag", "#" + tm.tag);
                    }
                    case RandomBlockMatch r -> {
                        o.addProperty("predicate_type", "minecraft:random_block_match");
                        o.add("block", r.block.toJson());
                        o.addProperty("probability", r.probability);
                    }
                    case RandomBlockStateMatch r -> {
                        o.addProperty("predicate_type", "minecraft:random_blockstate_match");
                        o.add("block_state", r.blockState.toJson());
                        o.addProperty("probability", r.probability);
                    }
                }
                return DataResult.success(o);
            } catch (RuntimeException e) {
                return DataResult.error(e::getMessage);
            }
        }

        default JsonObject toJson() {
            return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        }
    }

    record RuleEntry(RuleTestData inputPredicate, Optional<RuleTestData> locationPredicate, BlockStateData outputState) {
        public RuleEntry {
            Objects.requireNonNull(inputPredicate, "inputPredicate");
            Objects.requireNonNull(locationPredicate, "locationPredicate");
            Objects.requireNonNull(outputState, "outputState");
        }
    }

    record Replacement(Identifier from, Identifier to) implements StructureProcessorData {
        public Replacement {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
        }
    }
    record Nop() implements StructureProcessorData {}
    record BlockIgnore(List<BlockStateData> blocks) implements StructureProcessorData {
        public BlockIgnore { blocks = List.copyOf(blocks); }
    }
    record BlockRot(float integrity, Optional<List<BlockStateData>> rottableBlocks) implements StructureProcessorData {
        public BlockRot {
            if (integrity < 0f || integrity > 1f) throw new IllegalArgumentException("Invalid integrity " + integrity);
            rottableBlocks = rottableBlocks.map(List::copyOf);
        }
    }
    record ProtectedBlocks(Optional<Identifier> tag, List<BlockStateData> blocks) implements StructureProcessorData {
        public ProtectedBlocks {
            Objects.requireNonNull(tag, "tag");
            blocks = List.copyOf(blocks);
        }
    }
    record Gravity(Heightmap.Types heightmap, int offset) implements StructureProcessorData {
        public Gravity { Objects.requireNonNull(heightmap, "heightmap"); }
    }
    record Rule(List<RuleEntry> rules) implements StructureProcessorData {
        public Rule { rules = List.copyOf(rules); }
    }
    record Custom(Identifier processorType, JsonObject raw) implements StructureProcessorData {
        public Custom {
            Objects.requireNonNull(processorType, "processorType");
            raw = raw.deepCopy();
            raw.addProperty("processor_type", processorType.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<StructureProcessorData> CODEC = Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json)));

    private static BlockStateData state(JsonElement el) {
        return BlockStateData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new);
    }

    private static DataResult<StructureProcessorData> decode(JsonObject o) {
        try {
            if (!o.has("processor_type")) {
                return DataResult.success(new Replacement(
                        Identifier.parse(o.get("from").getAsString()),
                        Identifier.parse(o.get("to").getAsString())));
            }
            var id = Identifier.parse(o.get("processor_type").getAsString());
            return DataResult.success(switch (id.toString()) {
                case "minecraft:nop" -> new Nop();
                case "minecraft:block_ignore" -> {
                    var blocks = new ArrayList<BlockStateData>();
                    for (var el : o.getAsJsonArray("blocks")) blocks.add(state(el));
                    yield new BlockIgnore(blocks);
                }
                case "minecraft:block_rot" -> {
                    Optional<List<BlockStateData>> rb = Optional.empty();
                    if (o.has("rottable_blocks")) {
                        var list = new ArrayList<BlockStateData>();
                        var el = o.get("rottable_blocks");
                        if (el.isJsonArray()) for (var c : el.getAsJsonArray()) list.add(state(c));
                        else list.add(state(el));
                        rb = Optional.of(list);
                    }
                    yield new BlockRot(o.get("integrity").getAsFloat(), rb);
                }
                case "minecraft:protected_blocks" -> {
                    var val = o.get("value");
                    if (val.isJsonPrimitive() && val.getAsString().startsWith("#")) {
                        yield new ProtectedBlocks(Optional.of(Identifier.parse(val.getAsString().substring(1))), List.of());
                    }
                    var list = new ArrayList<BlockStateData>();
                    if (val.isJsonArray()) for (var c : val.getAsJsonArray()) list.add(state(c));
                    else list.add(state(val));
                    yield new ProtectedBlocks(Optional.empty(), list);
                }
                case "minecraft:gravity" -> new Gravity(
                        Heightmap.Types.fromName(o.get("heightmap").getAsString()),
                        o.has("offset") ? o.get("offset").getAsInt() : 0);
                case "minecraft:rule" -> {
                    var rules = new ArrayList<RuleEntry>();
                    for (var el : o.getAsJsonArray("rules")) {
                        var ro = el.getAsJsonObject();
                        var input = RuleTestData.CODEC.parse(JsonOps.INSTANCE, ro.get("input_predicate")).getOrThrow(IllegalArgumentException::new);
                        var loc = ro.has("location_predicate")
                                ? Optional.of(RuleTestData.CODEC.parse(JsonOps.INSTANCE, ro.get("location_predicate")).getOrThrow(IllegalArgumentException::new))
                                : Optional.<RuleTestData>empty();
                        rules.add(new RuleEntry(input, loc, state(ro.get("output_state"))));
                    }
                    yield new Rule(rules);
                }
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<JsonObject> encode(StructureProcessorData value) {
        try {
            return DataResult.success(switch (value) {
                case Replacement r -> {
                    var o = new JsonObject();
                    o.addProperty("from", r.from.toString());
                    o.addProperty("to", r.to.toString());
                    yield o;
                }
                case Custom c -> c.raw();
                case Nop ignored -> typed("minecraft:nop");
                case BlockIgnore bi -> {
                    var o = typed("minecraft:block_ignore");
                    var arr = new JsonArray();
                    for (var s : bi.blocks) arr.add(s.toJson());
                    o.add("blocks", arr);
                    yield o;
                }
                case BlockRot br -> {
                    var o = typed("minecraft:block_rot");
                    o.addProperty("integrity", br.integrity);
                    br.rottableBlocks.ifPresent(list -> {
                        var arr = new JsonArray();
                        for (var s : list) arr.add(s.toJson());
                        o.add("rottable_blocks", arr);
                    });
                    yield o;
                }
                case ProtectedBlocks pb -> {
                    var o = typed("minecraft:protected_blocks");
                    if (pb.tag.isPresent()) {
                        o.addProperty("value", "#" + pb.tag.get());
                    } else {
                        var arr = new JsonArray();
                        for (var s : pb.blocks) arr.add(s.toJson());
                        o.add("value", arr);
                    }
                    yield o;
                }
                case Gravity g -> {
                    var o = typed("minecraft:gravity");
                    o.addProperty("heightmap", g.heightmap.name());
                    o.addProperty("offset", g.offset);
                    yield o;
                }
                case Rule r -> {
                    var o = typed("minecraft:rule");
                    var arr = new JsonArray();
                    for (var entry : r.rules) {
                        var ro = new JsonObject();
                        ro.add("input_predicate", entry.inputPredicate.toJson());
                        entry.locationPredicate.ifPresent(loc -> ro.add("location_predicate", loc.toJson()));
                        ro.add("output_state", entry.outputState.toJson());
                        arr.add(ro);
                    }
                    o.add("rules", arr);
                    yield o;
                }
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static JsonObject typed(String type) {
        var o = new JsonObject();
        o.addProperty("processor_type", type);
        return o;
    }

    default JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    static Replacement replace(Identifier from, Identifier to) { return new Replacement(from, to); }
    static Nop nop() { return new Nop(); }
    static BlockIgnore blockIgnore(BlockStateData... blocks) { return new BlockIgnore(List.of(blocks)); }
    static BlockIgnore blockIgnore(Identifier... blocks) {
        return new BlockIgnore(Arrays.stream(blocks).map(BlockStateData::of).toList());
    }
    static BlockRot blockRot(float integrity) { return new BlockRot(integrity, Optional.empty()); }
    static BlockRot blockRot(float integrity, List<BlockStateData> rottable) { return new BlockRot(integrity, Optional.of(rottable)); }
    static ProtectedBlocks protectedTag(Identifier tag) { return new ProtectedBlocks(Optional.of(tag), List.of()); }
    static ProtectedBlocks protectedBlocks(BlockStateData... blocks) { return new ProtectedBlocks(Optional.empty(), List.of(blocks)); }
    static Gravity gravity(Heightmap.Types heightmap, int offset) { return new Gravity(heightmap, offset); }
    static Rule rule(RuleEntry... rules) { return new Rule(List.of(rules)); }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
