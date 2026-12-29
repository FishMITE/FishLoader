package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.VerticalAnchor;

/** Strongly-typed bidirectional Codec data model for height providers. */
public sealed interface HeightProviderData {
    record Constant(VerticalAnchor value) implements HeightProviderData {
        public Constant { Objects.requireNonNull(value, "value"); }
    }

    record Uniform(VerticalAnchor minInclusive, VerticalAnchor maxInclusive) implements HeightProviderData {
        public Uniform {
            Objects.requireNonNull(minInclusive, "minInclusive");
            Objects.requireNonNull(maxInclusive, "maxInclusive");
        }
    }

    record Trapezoid(VerticalAnchor minInclusive, VerticalAnchor maxInclusive, int plateau) implements HeightProviderData {
        public Trapezoid {
            Objects.requireNonNull(minInclusive, "minInclusive");
            Objects.requireNonNull(maxInclusive, "maxInclusive");
        }
    }

    record BiasedToBottom(VerticalAnchor minInclusive, VerticalAnchor maxInclusive, int inner) implements HeightProviderData {
        public BiasedToBottom {
            Objects.requireNonNull(minInclusive, "minInclusive");
            Objects.requireNonNull(maxInclusive, "maxInclusive");
            if (inner < 1) throw new IllegalArgumentException("inner must be >= 1");
        }
    }

    record VeryBiasedToBottom(VerticalAnchor minInclusive, VerticalAnchor maxInclusive, int inner) implements HeightProviderData {
        public VeryBiasedToBottom {
            Objects.requireNonNull(minInclusive, "minInclusive");
            Objects.requireNonNull(maxInclusive, "maxInclusive");
            if (inner < 1) throw new IllegalArgumentException("inner must be >= 1");
        }
    }

    record Entry(int weight, HeightProviderData data) {
        public Entry {
            if (weight < 1) throw new IllegalArgumentException("weight must be >= 1");
            Objects.requireNonNull(data, "data");
        }

        public static final Codec<Entry> CODEC = Codec.lazyInitialized(() -> RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("weight").forGetter(Entry::weight),
                HeightProviderData.CODEC.fieldOf("data").forGetter(Entry::data)
        ).apply(i, Entry::new)));
    }

    record WeightedList(List<Entry> distribution) implements HeightProviderData {
        public WeightedList {
            distribution = List.copyOf(distribution);
            if (distribution.isEmpty()) throw new IllegalArgumentException("Empty weighted_list distribution");
        }
    }

    Codec<HeightProviderData> CODEC = Codec.lazyInitialized(() -> Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue()),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json))));

    private static DataResult<HeightProviderData> decode(JsonElement json) {
        try {
            if (!json.isJsonObject()) return DataResult.error(() -> "Expected height provider object");
            var o = json.getAsJsonObject();
            if (!o.has("type")) {
                return VerticalAnchor.CODEC.parse(JsonOps.INSTANCE, o).map(Constant::new);
            }
            String type = Identifier.parse(o.get("type").getAsString()).toString();
            return switch (type) {
                case "minecraft:constant" -> VerticalAnchor.CODEC.parse(JsonOps.INSTANCE, o.get("value")).map(Constant::new);
                case "minecraft:uniform" -> DataResult.success(new Uniform(anchor(o, "min_inclusive"), anchor(o, "max_inclusive")));
                case "minecraft:trapezoid" -> DataResult.success(new Trapezoid(
                        anchor(o, "min_inclusive"), anchor(o, "max_inclusive"),
                        o.has("plateau") ? o.get("plateau").getAsInt() : 0));
                case "minecraft:biased_to_bottom" -> DataResult.success(new BiasedToBottom(
                        anchor(o, "min_inclusive"), anchor(o, "max_inclusive"),
                        o.has("inner") ? o.get("inner").getAsInt() : 1));
                case "minecraft:very_biased_to_bottom" -> DataResult.success(new VeryBiasedToBottom(
                        anchor(o, "min_inclusive"), anchor(o, "max_inclusive"),
                        o.has("inner") ? o.get("inner").getAsInt() : 1));
                case "minecraft:weighted_list" -> Entry.CODEC.listOf().parse(JsonOps.INSTANCE, o.get("distribution"))
                        .map(WeightedList::new);
                default -> DataResult.error(() -> "Unsupported height provider " + type);
            };
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<JsonElement> encode(HeightProviderData value) {
        try {
            return DataResult.success(switch (value) {
                case Constant c -> VerticalAnchor.CODEC.encodeStart(JsonOps.INSTANCE, c.value()).getOrThrow();
                case Uniform u -> {
                    var o = typed("minecraft:uniform");
                    o.add("min_inclusive", encodeAnchor(u.minInclusive()));
                    o.add("max_inclusive", encodeAnchor(u.maxInclusive()));
                    yield o;
                }
                case Trapezoid t -> {
                    var o = typed("minecraft:trapezoid");
                    o.add("min_inclusive", encodeAnchor(t.minInclusive()));
                    o.add("max_inclusive", encodeAnchor(t.maxInclusive()));
                    if (t.plateau() != 0) o.addProperty("plateau", t.plateau());
                    yield o;
                }
                case BiasedToBottom b -> {
                    var o = typed("minecraft:biased_to_bottom");
                    o.add("min_inclusive", encodeAnchor(b.minInclusive()));
                    o.add("max_inclusive", encodeAnchor(b.maxInclusive()));
                    if (b.inner() != 1) o.addProperty("inner", b.inner());
                    yield o;
                }
                case VeryBiasedToBottom b -> {
                    var o = typed("minecraft:very_biased_to_bottom");
                    o.add("min_inclusive", encodeAnchor(b.minInclusive()));
                    o.add("max_inclusive", encodeAnchor(b.maxInclusive()));
                    if (b.inner() != 1) o.addProperty("inner", b.inner());
                    yield o;
                }
                case WeightedList w -> {
                    var o = typed("minecraft:weighted_list");
                    o.add("distribution", Entry.CODEC.listOf().encodeStart(JsonOps.INSTANCE, w.distribution()).getOrThrow());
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

    private static VerticalAnchor anchor(JsonObject o, String key) {
        if (!o.has(key)) throw new IllegalArgumentException("Missing $." + key);
        return VerticalAnchor.CODEC.parse(JsonOps.INSTANCE, o.get(key)).getOrThrow(IllegalArgumentException::new);
    }

    private static JsonElement encodeAnchor(VerticalAnchor anchor) {
        return VerticalAnchor.CODEC.encodeStart(JsonOps.INSTANCE, anchor).getOrThrow(IllegalArgumentException::new);
    }

    default JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    static Constant constant(VerticalAnchor value) { return new Constant(value); }
    static Uniform uniform(VerticalAnchor min, VerticalAnchor max) { return new Uniform(min, max); }
    static Trapezoid trapezoid(VerticalAnchor min, VerticalAnchor max, int plateau) { return new Trapezoid(min, max, plateau); }
    static BiasedToBottom biasedToBottom(VerticalAnchor min, VerticalAnchor max, int inner) { return new BiasedToBottom(min, max, inner); }
    static VeryBiasedToBottom veryBiasedToBottom(VerticalAnchor min, VerticalAnchor max, int inner) { return new VeryBiasedToBottom(min, max, inner); }
    static WeightedList weightedList(List<Entry> distribution) { return new WeightedList(distribution); }
}
