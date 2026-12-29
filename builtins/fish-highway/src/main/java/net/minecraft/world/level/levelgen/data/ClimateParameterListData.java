package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;

/** Strongly-typed bidirectional Codec data model for {@code multi_noise_biome_source_parameter_list}. */
public record ClimateParameterListData(List<Entry> biomes) {
    public record Span(float min, float max) {
        public Span {
            if (!Float.isFinite(min) || !Float.isFinite(max) || min < -2f || max > 2f || min > max)
                throw new IllegalArgumentException("Invalid climate span [" + min + ", " + max + "]");
        }

        public static Span point(float value) { return new Span(value, value); }
        public static Span of(float min, float max) { return new Span(min, max); }

        public static final Codec<Span> CODEC = Codec.PASSTHROUGH.flatXmap(
                d -> {
                    try {
                        var el = d.convert(JsonOps.INSTANCE).getValue();
                        if (el.isJsonArray()) {
                            var a = el.getAsJsonArray();
                            if (a.size() != 2) return DataResult.error(() -> "Expected two endpoints");
                            return DataResult.success(new Span(a.get(0).getAsFloat(), a.get(1).getAsFloat()));
                        }
                        if (el.isJsonObject()) {
                            var o = el.getAsJsonObject();
                            return DataResult.success(new Span(o.get("min").getAsFloat(), o.get("max").getAsFloat()));
                        }
                        float v = el.getAsFloat();
                        return DataResult.success(new Span(v, v));
                    } catch (RuntimeException e) {
                        return DataResult.error(e::getMessage);
                    }
                },
                span -> {
                    JsonElement out;
                    if (span.min == span.max) out = new JsonPrimitive(span.min);
                    else {
                        var a = new JsonArray();
                        a.add(span.min);
                        a.add(span.max);
                        out = a;
                    }
                    return DataResult.success(new Dynamic<>(JsonOps.INSTANCE, out));
                });
    }

    public record ParameterPointData(Span temperature, Span humidity, Span continentalness,
                                     Span erosion, Span depth, Span weirdness, float offset) {
        public ParameterPointData {
            Objects.requireNonNull(temperature, "temperature");
            Objects.requireNonNull(humidity, "humidity");
            Objects.requireNonNull(continentalness, "continentalness");
            Objects.requireNonNull(erosion, "erosion");
            Objects.requireNonNull(depth, "depth");
            Objects.requireNonNull(weirdness, "weirdness");
            if (offset < 0f || offset > 1f) throw new IllegalArgumentException("offset outside [0,1]");
        }

        public static final Codec<ParameterPointData> CODEC = RecordCodecBuilder.create(i -> i.group(
                Span.CODEC.fieldOf("temperature").forGetter(ParameterPointData::temperature),
                Span.CODEC.fieldOf("humidity").forGetter(ParameterPointData::humidity),
                Span.CODEC.fieldOf("continentalness").forGetter(ParameterPointData::continentalness),
                Span.CODEC.fieldOf("erosion").forGetter(ParameterPointData::erosion),
                Span.CODEC.fieldOf("depth").forGetter(ParameterPointData::depth),
                Span.CODEC.fieldOf("weirdness").forGetter(ParameterPointData::weirdness),
                Codec.floatRange(0f, 1f).fieldOf("offset").forGetter(ParameterPointData::offset)
        ).apply(i, ParameterPointData::new));

        public static ParameterPointData of(Span temp, Span humidity, Span continentalness,
                                            Span erosion, Span depth, Span weirdness, float offset) {
            return new ParameterPointData(temp, humidity, continentalness, erosion, depth, weirdness, offset);
        }

        public static ParameterPointData zero() {
            var z = Span.point(0f);
            return new ParameterPointData(z, z, z, z, z, z, 0f);
        }
    }

    public record Entry(Identifier biome, ParameterPointData parameters) {
        public Entry {
            Objects.requireNonNull(biome, "biome");
            Objects.requireNonNull(parameters, "parameters");
        }

        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("biome").forGetter(Entry::biome),
                ParameterPointData.CODEC.fieldOf("parameters").forGetter(Entry::parameters)
        ).apply(i, Entry::new));
    }

    public ClimateParameterListData {
        biomes = List.copyOf(biomes);
    }

    public static final Codec<ClimateParameterListData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("biomes").forGetter(ClimateParameterListData::biomes)
    ).apply(i, ClimateParameterListData::new));

    public JsonObject toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
    }

    public static ClimateParameterListData of(Entry... entries) { return new ClimateParameterListData(List.of(entries)); }
}
