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

/** Strongly-typed bidirectional Codec data model for {@code material_rule} (SurfaceRules.RuleSource). */
public sealed interface MaterialRuleData {
    record Ref(Identifier id) implements MaterialRuleData {
        public Ref { Objects.requireNonNull(id, "id"); }
    }
    record Block(BlockStateData resultState) implements MaterialRuleData {
        public Block { Objects.requireNonNull(resultState, "resultState"); }
    }
    record Sequence(List<MaterialRuleData> sequence) implements MaterialRuleData {
        public Sequence { sequence = List.copyOf(sequence); }
    }
    record Condition(MaterialConditionData ifTrue, MaterialRuleData thenRun) implements MaterialRuleData {
        public Condition {
            Objects.requireNonNull(ifTrue, "ifTrue");
            Objects.requireNonNull(thenRun, "thenRun");
        }
    }
    record Bandlands(List<BlockStateData> bands, Optional<DensityFunctionData> offset) implements MaterialRuleData {
        public Bandlands {
            bands = List.copyOf(bands);
            if (bands.isEmpty()) throw new IllegalArgumentException("Empty bands");
            Objects.requireNonNull(offset, "offset");
        }
    }
    record OreVein(BlockStateData oreBlock, BlockStateData rawOreBlock, BlockStateData fillerBlock,
                   float rawOreChance, DensityFunctionData density, DensityFunctionData richness,
                   DensityFunctionData fillerGap) implements MaterialRuleData {
        public OreVein {
            Objects.requireNonNull(oreBlock, "oreBlock");
            Objects.requireNonNull(rawOreBlock, "rawOreBlock");
            Objects.requireNonNull(fillerBlock, "fillerBlock");
            if (rawOreChance < 0 || rawOreChance > 1) throw new IllegalArgumentException("Invalid raw_ore_chance");
            Objects.requireNonNull(density, "density");
            Objects.requireNonNull(richness, "richness");
            Objects.requireNonNull(fillerGap, "fillerGap");
        }
    }
    record Custom(Identifier type, JsonObject raw) implements MaterialRuleData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<MaterialRuleData> CODEC = Codec.lazyInitialized(() -> Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue(), 0),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json))));

    private static DataResult<MaterialRuleData> decode(JsonElement json, int depth) {
        if (depth > 64) return DataResult.error(() -> "Material rule nesting exceeds 64");
        try {
            if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
                return DataResult.success(new Ref(Identifier.parse(json.getAsString())));
            }
            var o = json.getAsJsonObject();
            var id = Identifier.parse(o.get("type").getAsString());
            return DataResult.success(switch (id.toString()) {
                case "minecraft:block" -> new Block(parseState(o.get("result_state")));
                case "minecraft:sequence" -> {
                    var list = new ArrayList<MaterialRuleData>();
                    for (var el : o.getAsJsonArray("sequence"))
                        list.add(decode(el, depth + 1).getOrThrow(IllegalArgumentException::new));
                    yield new Sequence(list);
                }
                case "minecraft:condition" -> new Condition(
                        MaterialConditionData.CODEC.parse(JsonOps.INSTANCE, o.get("if_true")).getOrThrow(IllegalArgumentException::new),
                        decode(o.get("then_run"), depth + 1).getOrThrow(IllegalArgumentException::new));
                case "minecraft:bandlands" -> {
                    var bands = new ArrayList<BlockStateData>();
                    for (var el : o.getAsJsonArray("bands")) bands.add(parseState(el));
                    Optional<DensityFunctionData> offset = o.has("offset")
                            ? Optional.of(DensityFunctionData.CODEC.parse(JsonOps.INSTANCE, o.get("offset")).getOrThrow(IllegalArgumentException::new))
                            : Optional.empty();
                    yield new Bandlands(bands, offset);
                }
                case "minecraft:ore_vein" -> new OreVein(
                        parseState(o.get("ore_block")), parseState(o.get("raw_ore_block")), parseState(o.get("filler_block")),
                        o.get("raw_ore_chance").getAsFloat(),
                        df(o.get("density")), df(o.get("richness")), df(o.get("filler_gap")));
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static BlockStateData parseState(JsonElement el) {
        return BlockStateData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new);
    }

    private static DensityFunctionData df(JsonElement el) {
        return DensityFunctionData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new);
    }

    private static DataResult<JsonElement> encode(MaterialRuleData value) {
        try {
            return DataResult.success(switch (value) {
                case Ref r -> new JsonPrimitive(r.id.toString());
                case Custom c -> c.raw();
                case Block b -> {
                    var o = typed("minecraft:block");
                    o.add("result_state", b.resultState.toJson());
                    yield o;
                }
                case Sequence s -> {
                    var o = typed("minecraft:sequence");
                    var arr = new JsonArray();
                    for (var r : s.sequence) arr.add(r.toJson());
                    o.add("sequence", arr);
                    yield o;
                }
                case Condition c -> {
                    var o = typed("minecraft:condition");
                    o.add("if_true", c.ifTrue.toJson());
                    o.add("then_run", c.thenRun.toJson());
                    yield o;
                }
                case Bandlands b -> {
                    var o = typed("minecraft:bandlands");
                    var arr = new JsonArray();
                    for (var s : b.bands) arr.add(s.toJson());
                    o.add("bands", arr);
                    b.offset.ifPresent(df -> o.add("offset", df.toJson()));
                    yield o;
                }
                case OreVein ov -> {
                    var o = typed("minecraft:ore_vein");
                    o.add("ore_block", ov.oreBlock.toJson());
                    o.add("raw_ore_block", ov.rawOreBlock.toJson());
                    o.add("filler_block", ov.fillerBlock.toJson());
                    o.addProperty("raw_ore_chance", ov.rawOreChance);
                    o.add("density", ov.density.toJson());
                    o.add("richness", ov.richness.toJson());
                    o.add("filler_gap", ov.fillerGap.toJson());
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
    static Block state(BlockStateData state) { return new Block(state); }
    static Block state(Identifier state) { return new Block(BlockStateData.of(state)); }
    static Block state(String state) { return new Block(BlockStateData.of(state)); }
    static Sequence sequence(MaterialRuleData... rules) { return new Sequence(List.of(rules)); }
    static Sequence sequence(List<MaterialRuleData> rules) { return new Sequence(rules); }
    static Condition ifTrue(MaterialConditionData condition, MaterialRuleData thenRun) { return new Condition(condition, thenRun); }
    static Bandlands bandlands(List<BlockStateData> bands) { return new Bandlands(bands, Optional.empty()); }
    static Bandlands bandlands(List<BlockStateData> bands, DensityFunctionData offset) { return new Bandlands(bands, Optional.of(offset)); }
    static OreVein oreVein(BlockStateData ore, BlockStateData rawOre, BlockStateData filler, float rawChance,
                           DensityFunctionData density, DensityFunctionData richness, DensityFunctionData fillerGap) {
        return new OreVein(ore, rawOre, filler, rawChance, density, richness, fillerGap);
    }
}
