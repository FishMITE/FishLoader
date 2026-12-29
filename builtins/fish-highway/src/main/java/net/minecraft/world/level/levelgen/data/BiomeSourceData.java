package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.resources.Identifier;

/** Strongly-typed bidirectional Codec data model for {@code biome_source}. */
public sealed interface BiomeSourceData {
    record Fixed(Identifier biome) implements BiomeSourceData {
        public Fixed { Objects.requireNonNull(biome, "biome"); }
    }
    record MultiNoisePreset(Identifier preset) implements BiomeSourceData {
        public MultiNoisePreset { Objects.requireNonNull(preset, "preset"); }
    }
    record MultiNoiseInline(List<ClimateParameterListData.Entry> biomes) implements BiomeSourceData {
        public MultiNoiseInline { biomes = List.copyOf(biomes); }
    }
    record Checkerboard(List<Identifier> biomes, int scale) implements BiomeSourceData {
        public Checkerboard {
            biomes = List.copyOf(biomes);
            if (biomes.isEmpty()) throw new IllegalArgumentException("Empty checkerboard biomes");
        }
    }
    record TheEnd() implements BiomeSourceData {}
    record Custom(Identifier type, JsonObject raw) implements BiomeSourceData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<BiomeSourceData> CODEC = Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json)));

    private static DataResult<BiomeSourceData> decode(JsonObject o) {
        try {
            var id = Identifier.parse(o.get("type").getAsString());
            return DataResult.success(switch (id.toString()) {
                case "minecraft:fixed" -> {
                    checkKeys(o, "type", "biome");
                    yield new Fixed(Identifier.parse(o.get("biome").getAsString()));
                }
                case "minecraft:multi_noise" -> {
                    checkKeys(o, "type", "preset", "biomes");
                    if (o.has("preset") == o.has("biomes"))
                        throw new IllegalArgumentException("Expected $.preset or $.biomes");
                    if (o.has("preset")) yield new MultiNoisePreset(Identifier.parse(o.get("preset").getAsString()));
                    var list = ClimateParameterListData.Entry.CODEC.listOf()
                            .parse(JsonOps.INSTANCE, o.get("biomes")).getOrThrow(IllegalArgumentException::new);
                    yield new MultiNoiseInline(list);
                }
                case "minecraft:checkerboard" -> {
                    checkKeys(o, "type", "biomes", "scale");
                    var ids = new ArrayList<Identifier>();
                    for (var el : o.getAsJsonArray("biomes")) ids.add(Identifier.parse(el.getAsString()));
                    yield new Checkerboard(ids, o.has("scale") ? o.get("scale").getAsInt() : 2);
                }
                case "minecraft:the_end" -> {
                    checkKeys(o, "type");
                    yield new TheEnd();
                }
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static void checkKeys(JsonObject o, String... keys) {
        var allowed = Set.of(keys);
        for (String key : o.keySet()) if (!allowed.contains(key))
            throw new IllegalArgumentException("Unsupported field " + key);
    }

    private static DataResult<JsonObject> encode(BiomeSourceData value) {
        try {
            return DataResult.success(switch (value) {
                case Fixed f -> {
                    var o = typed("minecraft:fixed");
                    o.addProperty("biome", f.biome.toString());
                    yield o;
                }
                case MultiNoisePreset m -> {
                    var o = typed("minecraft:multi_noise");
                    o.addProperty("preset", m.preset.toString());
                    yield o;
                }
                case MultiNoiseInline m -> {
                    var o = typed("minecraft:multi_noise");
                    o.add("biomes", ClimateParameterListData.Entry.CODEC.listOf()
                            .encodeStart(JsonOps.INSTANCE, m.biomes).getOrThrow());
                    yield o;
                }
                case Checkerboard c -> {
                    var o = typed("minecraft:checkerboard");
                    var arr = new JsonArray();
                    for (var id : c.biomes) arr.add(id.toString());
                    o.add("biomes", arr);
                    o.addProperty("scale", c.scale);
                    yield o;
                }
                case TheEnd ignored -> typed("minecraft:the_end");
                case Custom c -> c.raw();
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

    default JsonObject toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
    }

    static Fixed fixed(Identifier biome) { return new Fixed(biome); }
    static MultiNoisePreset multiNoise(Identifier preset) { return new MultiNoisePreset(preset); }
    static MultiNoiseInline multiNoise(List<ClimateParameterListData.Entry> biomes) { return new MultiNoiseInline(biomes); }
    static Checkerboard checkerboard(List<Identifier> biomes, int scale) { return new Checkerboard(biomes, scale); }
    static TheEnd theEnd() { return new TheEnd(); }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
