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
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.JsonFields.*;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Strongly-typed bidirectional Codec data model for block state providers. */
public sealed interface BlockStateProviderData {
    record Simple(BlockStateData state) implements BlockStateProviderData {
        public Simple { Objects.requireNonNull(state, "state"); }
    }

    record Entry(BlockStateData data, int weight) {
        public Entry {
            Objects.requireNonNull(data, "data");
            if (weight < 1) throw new IllegalArgumentException("weight must be >= 1");
        }
    }

    record Weighted(List<Entry> entries) implements BlockStateProviderData {
        public Weighted {
            entries = List.copyOf(entries);
            if (entries.isEmpty()) throw new IllegalArgumentException("Empty weighted provider");
        }
    }

    record Rule(BlockPredicateData ifTrue, BlockStateProviderData then) {
        public Rule {
            Objects.requireNonNull(ifTrue, "ifTrue");
            Objects.requireNonNull(then, "then");
        }
    }

    record RuleBased(Optional<BlockStateProviderData> fallback, List<Rule> rules) implements BlockStateProviderData {
        public RuleBased {
            Objects.requireNonNull(fallback, "fallback");
            rules = List.copyOf(rules);
        }
    }

    record Noise(long seed, NormalNoise noise, float scale, List<BlockStateData> states) implements BlockStateProviderData {
        public Noise {
            Objects.requireNonNull(noise, "noise");
            states = List.copyOf(states);
            if (states.isEmpty()) throw new IllegalArgumentException("Empty noise_provider states");
        }
    }

    record NoiseThreshold(long seed, NormalNoise noise, float scale, float threshold, float highChance,
                          BlockStateData defaultState, List<BlockStateData> lowStates,
                          List<BlockStateData> highStates) implements BlockStateProviderData {
        public NoiseThreshold {
            Objects.requireNonNull(noise, "noise");
            Objects.requireNonNull(defaultState, "defaultState");
            lowStates = List.copyOf(lowStates);
            highStates = List.copyOf(highStates);
        }
    }

    Codec<BlockStateProviderData> CODEC = Codec.lazyInitialized(() -> Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue(), 0),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json))));

    private static DataResult<BlockStateProviderData> decode(JsonElement json, int depth) {
        if (depth > 32) return DataResult.error(() -> "Provider nesting exceeds 32");
        try {
            if (json.isJsonArray()) return DataResult.success(parseWeighted(json.getAsJsonArray(), "state"));
            if (!json.isJsonObject() || !json.getAsJsonObject().has("type")) {
                return DataResult.success(new Simple(parseState(json)));
            }
            var o = json.getAsJsonObject();
            String type = Identifier.parse(string(o.get("type"), "type")).toString();
            return DataResult.success(switch (type) {
                case "minecraft:simple", "minecraft:simple_state_provider" -> new Simple(parseState(o.get("state")));
                case "minecraft:weighted", "minecraft:weighted_state_provider" ->
                        parseWeighted(o.getAsJsonArray("entries"), "data");
                case "minecraft:rule_based", "minecraft:rule_based_state_provider" -> {
                    var rules = new ArrayList<Rule>();
                    for (var el : o.getAsJsonArray("rules")) {
                        var ro = el.getAsJsonObject();
                        var pred = BlockPredicateData.CODEC.parse(JsonOps.INSTANCE, ro.get("if_true"))
                                .getOrThrow(IllegalArgumentException::new);
                        var then = decode(ro.get("then"), depth + 1).getOrThrow(IllegalArgumentException::new);
                        rules.add(new Rule(pred, then));
                    }
                    Optional<BlockStateProviderData> fallback = o.has("fallback")
                            ? Optional.of(decode(o.get("fallback"), depth + 1).getOrThrow(IllegalArgumentException::new))
                            : Optional.empty();
                    yield new RuleBased(fallback, rules);
                }
                case "minecraft:noise_provider" -> new Noise(
                        o.get("seed").getAsLong(),
                        NormalNoise.CODEC.parse(JsonOps.INSTANCE, o.get("noise")).getOrThrow(IllegalArgumentException::new),
                        value(o, "scale"),
                        parseStates(o.getAsJsonArray("states")));
                case "minecraft:noise_threshold_provider" -> new NoiseThreshold(
                        o.get("seed").getAsLong(),
                        NormalNoise.CODEC.parse(JsonOps.INSTANCE, o.get("noise")).getOrThrow(IllegalArgumentException::new),
                        value(o, "scale"),
                        value(o, "threshold"),
                        value(o, "high_chance"),
                        parseState(o.get("default_state")),
                        parseStates(o.getAsJsonArray("low_states")),
                        parseStates(o.getAsJsonArray("high_states")));
                default -> throw new IllegalArgumentException("Unsupported state provider " + type);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static BlockStateData parseState(JsonElement el) {
        return BlockStateData.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new);
    }

    private static List<BlockStateData> parseStates(JsonArray arr) {
        var list = new ArrayList<BlockStateData>(arr.size());
        for (var el : arr) list.add(parseState(el));
        return list;
    }

    private static Weighted parseWeighted(JsonArray arr, String key) {
        var entries = new ArrayList<Entry>(arr.size());
        for (var el : arr) {
            var eo = el.getAsJsonObject();
            entries.add(new Entry(parseState(eo.get(key)), integer(eo, "weight")));
        }
        return new Weighted(entries);
    }

    private static DataResult<JsonElement> encode(BlockStateProviderData value) {
        try {
            var o = new JsonObject();
            switch (value) {
                case Simple s -> {
                    o.addProperty("type", "minecraft:simple_state_provider");
                    o.add("state", s.state.toJson());
                }
                case Weighted w -> {
                    o.addProperty("type", "minecraft:weighted_state_provider");
                    var arr = new JsonArray();
                    for (var e : w.entries) {
                        var eo = new JsonObject();
                        eo.add("data", e.data.toJson());
                        eo.addProperty("weight", e.weight);
                        arr.add(eo);
                    }
                    o.add("entries", arr);
                }
                case RuleBased rb -> {
                    o.addProperty("type", "minecraft:rule_based_state_provider");
                    rb.fallback.ifPresent(f -> o.add("fallback", encode(f).getOrThrow()));
                    var arr = new JsonArray();
                    for (var r : rb.rules) {
                        var ro = new JsonObject();
                        ro.add("if_true", r.ifTrue.toJson());
                        ro.add("then", encode(r.then).getOrThrow());
                        arr.add(ro);
                    }
                    o.add("rules", arr);
                }
                case Noise n -> {
                    o.addProperty("type", "minecraft:noise_provider");
                    o.addProperty("seed", n.seed);
                    o.add("noise", NormalNoise.CODEC.encodeStart(JsonOps.INSTANCE, n.noise).getOrThrow());
                    o.addProperty("scale", n.scale);
                    o.add("states", encodeStates(n.states));
                }
                case NoiseThreshold nt -> {
                    o.addProperty("type", "minecraft:noise_threshold_provider");
                    o.addProperty("seed", nt.seed);
                    o.add("noise", NormalNoise.CODEC.encodeStart(JsonOps.INSTANCE, nt.noise).getOrThrow());
                    o.addProperty("scale", nt.scale);
                    o.addProperty("threshold", nt.threshold);
                    o.addProperty("high_chance", nt.highChance);
                    o.add("default_state", nt.defaultState.toJson());
                    o.add("low_states", encodeStates(nt.lowStates));
                    o.add("high_states", encodeStates(nt.highStates));
                }
            }
            return DataResult.success(o);
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static JsonArray encodeStates(List<BlockStateData> states) {
        var arr = new JsonArray();
        for (var s : states) arr.add(s.toJson());
        return arr;
    }

    default JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    static Simple simple(BlockStateData state) { return new Simple(state); }
    static Simple simple(Identifier state) { return new Simple(BlockStateData.of(state)); }
    static Simple simple(String state) { return new Simple(BlockStateData.of(state)); }
    static Weighted weighted(List<Entry> entries) { return new Weighted(entries); }
    static RuleBased ruleBased(Optional<BlockStateProviderData> fallback, List<Rule> rules) { return new RuleBased(fallback, rules); }
    static RuleBased ruleBased(BlockStateProviderData fallback, List<Rule> rules) { return new RuleBased(Optional.of(fallback), rules); }
    static RuleBased ruleBased(List<Rule> rules) { return new RuleBased(Optional.empty(), rules); }
    static Noise noise(long seed, NormalNoise noise, float scale, List<BlockStateData> states) {
        return new Noise(seed, noise, scale, states);
    }
    static NoiseThreshold noiseThreshold(long seed, NormalNoise noise, float scale, float threshold,
                                         float highChance, BlockStateData defaultState,
                                         List<BlockStateData> lowStates, List<BlockStateData> highStates) {
        return new NoiseThreshold(seed, noise, scale, threshold, highChance, defaultState, lowStates, highStates);
    }
}
