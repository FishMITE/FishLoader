package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** Strongly-typed bidirectional Codec data model for {@code structure_set.placement}. */
public sealed interface StructurePlacementData {
    record ExclusionZone(Identifier otherSet, int chunkCount) {
        public ExclusionZone {
            Objects.requireNonNull(otherSet, "otherSet");
            if (chunkCount < 1 || chunkCount > 16) throw new IllegalArgumentException("chunk_count outside [1,16]");
        }
    }

    Optional<ExclusionZone> exclusionZone();

    record Origin(Optional<ExclusionZone> exclusionZone) implements StructurePlacementData {
        public Origin { Objects.requireNonNull(exclusionZone, "exclusionZone"); }
    }
    record DimensionOrigin(Optional<ExclusionZone> exclusionZone) implements StructurePlacementData {
        public DimensionOrigin { Objects.requireNonNull(exclusionZone, "exclusionZone"); }
    }
    record RandomSpread(int spacing, int separation, int salt, String spreadType,
                        Optional<ExclusionZone> exclusionZone) implements StructurePlacementData {
        public RandomSpread {
            if (!spreadType.equals("linear") && !spreadType.equals("triangular"))
                throw new IllegalArgumentException("Invalid spread_type " + spreadType);
            Objects.requireNonNull(exclusionZone, "exclusionZone");
        }
    }
    record ConcentricRings(int distance, int spread, int count,
                           Optional<ExclusionZone> exclusionZone) implements StructurePlacementData {
        public ConcentricRings { Objects.requireNonNull(exclusionZone, "exclusionZone"); }
    }
    record Custom(Identifier type, JsonObject raw, Optional<ExclusionZone> exclusionZone) implements StructurePlacementData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
            Objects.requireNonNull(exclusionZone, "exclusionZone");
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    default StructurePlacementData excluding(Identifier otherSet, int chunkCount) {
        var ex = Optional.of(new ExclusionZone(otherSet, chunkCount));
        return switch (this) {
            case Origin ignored -> new Origin(ex);
            case DimensionOrigin ignored -> new DimensionOrigin(ex);
            case RandomSpread r -> new RandomSpread(r.spacing, r.separation, r.salt, r.spreadType, ex);
            case ConcentricRings c -> new ConcentricRings(c.distance, c.spread, c.count, ex);
            case Custom c -> new Custom(c.type, c.raw(), ex);
        };
    }

    Codec<StructurePlacementData> CODEC = Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json)));

    private static DataResult<StructurePlacementData> decode(JsonObject o) {
        try {
            var id = Identifier.parse(o.get("type").getAsString());
            Optional<ExclusionZone> ex = Optional.empty();
            if (o.has("exclusion_zone")) {
                var exo = o.getAsJsonObject("exclusion_zone");
                ex = Optional.of(new ExclusionZone(
                        Identifier.parse(exo.get("other_set").getAsString()),
                        exo.get("chunk_count").getAsInt()));
            }
            return DataResult.success(switch (id.toString()) {
                case "minecraft:origin" -> new Origin(ex);
                case "minecraft:dimension_origin" -> new DimensionOrigin(ex);
                case "minecraft:random_spread" -> new RandomSpread(
                        o.get("spacing").getAsInt(), o.get("separation").getAsInt(), o.get("salt").getAsInt(),
                        o.has("spread_type") ? o.get("spread_type").getAsString() : "linear", ex);
                case "minecraft:concentric_rings" -> new ConcentricRings(
                        o.get("distance").getAsInt(), o.get("spread").getAsInt(), o.get("count").getAsInt(), ex);
                default -> new Custom(id, o, ex);
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<JsonObject> encode(StructurePlacementData value) {
        try {
            var o = switch (value) {
                case Origin ignored -> typed("minecraft:origin");
                case DimensionOrigin ignored -> typed("minecraft:dimension_origin");
                case RandomSpread r -> {
                    var obj = typed("minecraft:random_spread");
                    obj.addProperty("spacing", r.spacing);
                    obj.addProperty("separation", r.separation);
                    obj.addProperty("salt", r.salt);
                    if (!r.spreadType.equals("linear")) obj.addProperty("spread_type", r.spreadType);
                    yield obj;
                }
                case ConcentricRings c -> {
                    var obj = typed("minecraft:concentric_rings");
                    obj.addProperty("distance", c.distance);
                    obj.addProperty("spread", c.spread);
                    obj.addProperty("count", c.count);
                    yield obj;
                }
                case Custom c -> c.raw();
            };
            value.exclusionZone().ifPresent(ex -> {
                var exo = new JsonObject();
                exo.addProperty("other_set", ex.otherSet.toString());
                exo.addProperty("chunk_count", ex.chunkCount);
                o.add("exclusion_zone", exo);
            });
            return DataResult.success(o);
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

    static Origin origin() { return new Origin(Optional.empty()); }
    static DimensionOrigin dimensionOrigin() { return new DimensionOrigin(Optional.empty()); }
    static RandomSpread randomSpread(int spacing, int separation, int salt) {
        return new RandomSpread(spacing, separation, salt, "linear", Optional.empty());
    }
    static RandomSpread randomSpread(int spacing, int separation, int salt, String spreadType) {
        return new RandomSpread(spacing, separation, salt, spreadType, Optional.empty());
    }
    static ConcentricRings concentricRings(int distance, int spread, int count) {
        return new ConcentricRings(distance, spread, count, Optional.empty());
    }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json, Optional.empty());
    }
}
