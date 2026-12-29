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
import net.minecraft.world.level.levelgen.VerticalAnchor;

/** Strongly-typed bidirectional Codec data model for block predicates. */
public sealed interface BlockPredicateData {
    Optional<List<Integer>> offset();

    private static Optional<List<Integer>> validateOffset(Optional<List<Integer>> offset) {
        Objects.requireNonNull(offset, "offset");
        if (offset.isPresent()) {
            var list = List.copyOf(offset.get());
            if (list.size() != 3) throw new IllegalArgumentException("Expected three offset coordinates");
            for (int v : list) if (v < -16 || v > 16) throw new IllegalArgumentException("Offset outside [-16,16]");
            return Optional.of(list);
        }
        return Optional.empty();
    }

    record True(Optional<List<Integer>> offset) implements BlockPredicateData {
        public True { offset = validateOffset(offset); }
    }
    record InsideWorldBounds(Optional<List<Integer>> offset) implements BlockPredicateData {
        public InsideWorldBounds { offset = validateOffset(offset); }
    }
    record HeightRange(VerticalAnchor minInclusive, VerticalAnchor maxInclusive, Optional<List<Integer>> offset) implements BlockPredicateData {
        public HeightRange {
            Objects.requireNonNull(minInclusive, "minInclusive");
            Objects.requireNonNull(maxInclusive, "maxInclusive");
            offset = validateOffset(offset);
        }
    }
    record MatchingBlocks(List<BlockStateData> blocks, Optional<List<Integer>> offset) implements BlockPredicateData {
        public MatchingBlocks {
            blocks = List.copyOf(blocks);
            if (blocks.isEmpty()) throw new IllegalArgumentException("Empty matching_blocks");
            offset = validateOffset(offset);
        }
    }
    record MatchingBlockTag(Identifier tag, Optional<List<Integer>> offset) implements BlockPredicateData {
        public MatchingBlockTag {
            Objects.requireNonNull(tag, "tag");
            offset = validateOffset(offset);
        }
    }
    record MatchingFluids(List<BlockStateData> fluids, Optional<List<Integer>> offset) implements BlockPredicateData {
        public MatchingFluids {
            fluids = List.copyOf(fluids);
            if (fluids.isEmpty()) throw new IllegalArgumentException("Empty matching_fluids");
            offset = validateOffset(offset);
        }
    }
    record Solid(Optional<List<Integer>> offset) implements BlockPredicateData {
        public Solid { offset = validateOffset(offset); }
    }
    record Replaceable(Optional<List<Integer>> offset) implements BlockPredicateData {
        public Replaceable { offset = validateOffset(offset); }
    }
    record BelowHeightmap(Heightmap.Types heightmap, Optional<List<Integer>> offset) implements BlockPredicateData {
        public BelowHeightmap {
            Objects.requireNonNull(heightmap, "heightmap");
            offset = validateOffset(offset);
        }
    }
    record HasSturdyFace(Optional<List<Integer>> offset) implements BlockPredicateData {
        public HasSturdyFace { offset = validateOffset(offset); }
    }
    record Not(BlockPredicateData predicate, Optional<List<Integer>> offset) implements BlockPredicateData {
        public Not {
            Objects.requireNonNull(predicate, "predicate");
            offset = validateOffset(offset);
        }
    }
    record AllOf(List<BlockPredicateData> predicates, Optional<List<Integer>> offset) implements BlockPredicateData {
        public AllOf {
            predicates = List.copyOf(predicates);
            offset = validateOffset(offset);
        }
    }
    record AnyOf(List<BlockPredicateData> predicates, Optional<List<Integer>> offset) implements BlockPredicateData {
        public AnyOf {
            predicates = List.copyOf(predicates);
            offset = validateOffset(offset);
        }
    }

    default BlockPredicateData withOffset(int dx, int dy, int dz) {
        var off = Optional.of(List.of(dx, dy, dz));
        return switch (this) {
            case True ignored -> new True(off);
            case InsideWorldBounds ignored -> new InsideWorldBounds(off);
            case HeightRange h -> new HeightRange(h.minInclusive, h.maxInclusive, off);
            case MatchingBlocks m -> new MatchingBlocks(m.blocks, off);
            case MatchingBlockTag m -> new MatchingBlockTag(m.tag, off);
            case MatchingFluids m -> new MatchingFluids(m.fluids, off);
            case Solid ignored -> new Solid(off);
            case Replaceable ignored -> new Replaceable(off);
            case BelowHeightmap b -> new BelowHeightmap(b.heightmap, off);
            case HasSturdyFace ignored -> new HasSturdyFace(off);
            case Not n -> new Not(n.predicate, off);
            case AllOf a -> new AllOf(a.predicates, off);
            case AnyOf a -> new AnyOf(a.predicates, off);
        };
    }

    Codec<BlockPredicateData> CODEC = Codec.lazyInitialized(() -> Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue(), 0),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json))));

    private static DataResult<BlockPredicateData> decode(JsonElement json, int depth) {
        if (depth > 32) return DataResult.error(() -> "Predicate nesting exceeds 32");
        try {
            if (!json.isJsonObject() || !json.getAsJsonObject().has("type")) {
                var state = BlockStateData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(IllegalArgumentException::new);
                return DataResult.success(new MatchingBlocks(List.of(state), Optional.empty()));
            }
            var o = json.getAsJsonObject();
            String type = Identifier.parse(o.get("type").getAsString()).toString();
            Optional<List<Integer>> offset = Optional.empty();
            if (o.has("offset")) {
                var arr = o.getAsJsonArray("offset");
                var list = new ArrayList<Integer>(arr.size());
                for (var el : arr) list.add(el.getAsInt());
                offset = Optional.of(list);
            }
            BlockPredicateData result = switch (type) {
                case "minecraft:true" -> new True(offset);
                case "minecraft:inside_world_bounds" -> new InsideWorldBounds(offset);
                case "minecraft:height_range" -> new HeightRange(
                        VerticalAnchor.CODEC.parse(JsonOps.INSTANCE, o.get("min_inclusive")).getOrThrow(IllegalArgumentException::new),
                        VerticalAnchor.CODEC.parse(JsonOps.INSTANCE, o.get("max_inclusive")).getOrThrow(IllegalArgumentException::new),
                        offset);
                case "minecraft:matching_blocks" -> new MatchingBlocks(parseStates(o.get("blocks")), offset);
                case "minecraft:matching_block_tag" -> {
                    String raw = o.get("tag").getAsString();
                    yield new MatchingBlockTag(Identifier.parse(raw.startsWith("#") ? raw.substring(1) : raw), offset);
                }
                case "minecraft:matching_fluids" -> new MatchingFluids(parseStates(o.get("fluids")), offset);
                case "minecraft:solid" -> new Solid(offset);
                case "minecraft:replaceable" -> new Replaceable(offset);
                case "minecraft:below_heightmap" ->
                        new BelowHeightmap(Heightmap.Types.fromName(o.get("heightmap").getAsString()), offset);
                case "minecraft:has_sturdy_face" -> new HasSturdyFace(offset);
                case "minecraft:not" -> new Not(decode(o.get("predicate"), depth + 1).getOrThrow(IllegalArgumentException::new), offset);
                case "minecraft:all_of" -> new AllOf(parseList(o.getAsJsonArray("predicates"), depth + 1), offset);
                case "minecraft:any_of" -> new AnyOf(parseList(o.getAsJsonArray("predicates"), depth + 1), offset);
                default -> throw new IllegalArgumentException("Unsupported block predicate " + type);
            };
            return DataResult.success(result);
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static List<BlockStateData> parseStates(JsonElement el) {
        if (el == null) throw new IllegalArgumentException("Missing state list");
        var list = new ArrayList<BlockStateData>();
        if (el.isJsonArray()) {
            for (var child : el.getAsJsonArray())
                list.add(BlockStateData.CODEC.parse(JsonOps.INSTANCE, child).getOrThrow(IllegalArgumentException::new));
        } else {
            list.add(BlockStateData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new));
        }
        return list;
    }

    private static List<BlockPredicateData> parseList(JsonArray arr, int depth) {
        var list = new ArrayList<BlockPredicateData>(arr.size());
        for (var el : arr) list.add(decode(el, depth).getOrThrow(IllegalArgumentException::new));
        return list;
    }

    private static DataResult<JsonElement> encode(BlockPredicateData value) {
        try {
            var o = new JsonObject();
            switch (value) {
                case True ignored -> o.addProperty("type", "minecraft:true");
                case InsideWorldBounds ignored -> o.addProperty("type", "minecraft:inside_world_bounds");
                case HeightRange h -> {
                    o.addProperty("type", "minecraft:height_range");
                    o.add("min_inclusive", VerticalAnchor.CODEC.encodeStart(JsonOps.INSTANCE, h.minInclusive).getOrThrow());
                    o.add("max_inclusive", VerticalAnchor.CODEC.encodeStart(JsonOps.INSTANCE, h.maxInclusive).getOrThrow());
                }
                case MatchingBlocks m -> {
                    o.addProperty("type", "minecraft:matching_blocks");
                    o.add("blocks", encodeStates(m.blocks));
                }
                case MatchingBlockTag m -> {
                    o.addProperty("type", "minecraft:matching_block_tag");
                    o.addProperty("tag", "#" + m.tag);
                }
                case MatchingFluids m -> {
                    o.addProperty("type", "minecraft:matching_fluids");
                    o.add("fluids", encodeStates(m.fluids));
                }
                case Solid ignored -> o.addProperty("type", "minecraft:solid");
                case Replaceable ignored -> o.addProperty("type", "minecraft:replaceable");
                case BelowHeightmap b -> {
                    o.addProperty("type", "minecraft:below_heightmap");
                    o.addProperty("heightmap", b.heightmap.name());
                }
                case HasSturdyFace ignored -> o.addProperty("type", "minecraft:has_sturdy_face");
                case Not n -> {
                    o.addProperty("type", "minecraft:not");
                    o.add("predicate", encode(n.predicate).getOrThrow());
                }
                case AllOf a -> {
                    o.addProperty("type", "minecraft:all_of");
                    o.add("predicates", encodeList(a.predicates));
                }
                case AnyOf a -> {
                    o.addProperty("type", "minecraft:any_of");
                    o.add("predicates", encodeList(a.predicates));
                }
            }
            value.offset().ifPresent(off -> {
                var arr = new JsonArray();
                for (int v : off) arr.add(v);
                o.add("offset", arr);
            });
            return DataResult.success(o);
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static JsonElement encodeStates(List<BlockStateData> states) {
        if (states.size() == 1) return states.getFirst().toJson();
        var arr = new JsonArray();
        for (var s : states) arr.add(s.toJson());
        return arr;
    }

    private static JsonArray encodeList(List<BlockPredicateData> list) {
        var arr = new JsonArray();
        for (var p : list) arr.add(encode(p).getOrThrow());
        return arr;
    }

    default JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    static True alwaysTrue() { return new True(Optional.empty()); }
    static InsideWorldBounds insideWorldBounds() { return new InsideWorldBounds(Optional.empty()); }
    static HeightRange heightRange(VerticalAnchor min, VerticalAnchor max) { return new HeightRange(min, max, Optional.empty()); }
    static MatchingBlocks matchingBlocks(BlockStateData... blocks) { return new MatchingBlocks(List.of(blocks), Optional.empty()); }
    static MatchingBlocks matchingBlocks(Identifier... blocks) {
        return new MatchingBlocks(Arrays.stream(blocks).map(BlockStateData::of).toList(), Optional.empty());
    }
    static MatchingBlocks matchingBlocks(String... blocks) {
        return new MatchingBlocks(Arrays.stream(blocks).map(BlockStateData::of).toList(), Optional.empty());
    }
    static MatchingBlockTag matchingTag(Identifier tag) { return new MatchingBlockTag(tag, Optional.empty()); }
    static MatchingFluids matchingFluids(BlockStateData... fluids) { return new MatchingFluids(List.of(fluids), Optional.empty()); }
    static MatchingFluids matchingFluids(Identifier... fluids) {
        return new MatchingFluids(Arrays.stream(fluids).map(BlockStateData::of).toList(), Optional.empty());
    }
    static Solid solid() { return new Solid(Optional.empty()); }
    static Replaceable replaceable() { return new Replaceable(Optional.empty()); }
    static BelowHeightmap belowHeightmap(Heightmap.Types heightmap) { return new BelowHeightmap(heightmap, Optional.empty()); }
    static HasSturdyFace hasSturdyFace() { return new HasSturdyFace(Optional.empty()); }
    static Not not(BlockPredicateData predicate) { return new Not(predicate, Optional.empty()); }
    static AllOf allOf(BlockPredicateData... predicates) { return new AllOf(List.of(predicates), Optional.empty()); }
    static AnyOf anyOf(BlockPredicateData... predicates) { return new AnyOf(List.of(predicates), Optional.empty()); }
}
