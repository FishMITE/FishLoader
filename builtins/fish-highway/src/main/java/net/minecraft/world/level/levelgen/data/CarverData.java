package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.Objects;
import net.minecraft.resources.Identifier;

/** Strongly-typed bidirectional Codec data model for configured carvers. */
public sealed interface CarverData {
    record Cave(float probability, HeightProviderData y, int count,
                float verticalRadiusMultiplier, float floorLevel) implements CarverData {
        public Cave { Objects.requireNonNull(y, "y"); }
    }

    record CanyonShape(float thickness, float yScale, float distanceFactor, int widthSmoothness) {
        public CanyonShape {
            if (distanceFactor <= 0f || distanceFactor > 1f)
                throw new IllegalArgumentException("Invalid canyon distance_factor " + distanceFactor);
        }
    }

    record Canyon(float probability, HeightProviderData y, CanyonShape shape) implements CarverData {
        public Canyon {
            Objects.requireNonNull(y, "y");
            Objects.requireNonNull(shape, "shape");
        }
    }

    record Custom(Identifier type, JsonObject raw) implements CarverData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<CarverData> CODEC = Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json)));

    private static DataResult<CarverData> decode(JsonObject o) {
        try {
            var id = Identifier.parse(o.get("type").getAsString());
            return DataResult.success(switch (id.toString()) {
                case "minecraft:cave" -> new Cave(
                        o.get("probability").getAsFloat(),
                        HeightProviderData.CODEC.parse(JsonOps.INSTANCE, o.get("y")).getOrThrow(IllegalArgumentException::new),
                        o.get("count").getAsInt(),
                        o.get("vertical_radius_multiplier").getAsFloat(),
                        o.get("floor_level").getAsFloat());
                case "minecraft:canyon" -> {
                    var sh = o.getAsJsonObject("shape");
                    yield new Canyon(
                            o.get("probability").getAsFloat(),
                            HeightProviderData.CODEC.parse(JsonOps.INSTANCE, o.get("y")).getOrThrow(IllegalArgumentException::new),
                            new CanyonShape(sh.get("thickness").getAsFloat(), sh.get("y_scale").getAsFloat(),
                                    sh.get("distance_factor").getAsFloat(), sh.get("width_smoothness").getAsInt()));
                }
                default -> new Custom(id, o);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<JsonObject> encode(CarverData value) {
        try {
            return DataResult.success(switch (value) {
                case Custom c -> c.raw();
                case Cave c -> {
                    var o = typed("minecraft:cave");
                    o.addProperty("probability", c.probability);
                    o.add("y", c.y.toJson());
                    o.addProperty("count", c.count);
                    o.addProperty("vertical_radius_multiplier", c.verticalRadiusMultiplier);
                    o.addProperty("floor_level", c.floorLevel);
                    yield o;
                }
                case Canyon c -> {
                    var o = typed("minecraft:canyon");
                    o.addProperty("probability", c.probability);
                    o.add("y", c.y.toJson());
                    var sh = new JsonObject();
                    sh.addProperty("thickness", c.shape.thickness);
                    sh.addProperty("y_scale", c.shape.yScale);
                    sh.addProperty("distance_factor", c.shape.distanceFactor);
                    sh.addProperty("width_smoothness", c.shape.widthSmoothness);
                    o.add("shape", sh);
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

    static Cave cave(float probability, HeightProviderData y, int count, float verticalRadiusMultiplier, float floorLevel) {
        return new Cave(probability, y, count, verticalRadiusMultiplier, floorLevel);
    }
    static Canyon canyon(float probability, HeightProviderData y, float thickness, float yScale, float distanceFactor, int widthSmoothness) {
        return new Canyon(probability, y, new CanyonShape(thickness, yScale, distanceFactor, widthSmoothness));
    }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
