package net.minecraft.world.level.dimension;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.levelgen.NoiseSettings;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public record DimensionType(int minY, int height, int logicalHeight, boolean hasSkyLight,
                            boolean hasCeiling, double coordinateScale, float ambientLight,
                            Skybox skybox, boolean hasFixedTime,
                            Map<Identifier, JsonElement> attributes,
                            List<Identifier> timelines,
                            Optional<Identifier> defaultClock) {
    public enum Skybox {
        NONE("none"),
        OVERWORLD("overworld"),
        END("end");

        private final String serializedName;
        Skybox(String name) { this.serializedName = name; }
        public String getSerializedName() { return serializedName; }

        public static DataResult<Skybox> fromName(String name) {
            return switch (name) {
                case "none" -> DataResult.success(NONE);
                case "overworld" -> DataResult.success(OVERWORLD);
                case "end" -> DataResult.success(END);
                default -> DataResult.error(() -> "Unsupported skybox " + name);
            };
        }

        public static final Codec<Skybox> CODEC = Codec.STRING.comapFlatMap(
                Skybox::fromName, Skybox::getSerializedName);
    }

    private static final Identifier SUN = Identifier.parse("minecraft:visual/sun_angle");
    private static final Identifier MOON = Identifier.parse("minecraft:visual/moon_angle");
    private static final Identifier STAR = Identifier.parse("minecraft:visual/star_angle");
    private static final Identifier STAR_BRIGHTNESS = Identifier.parse("minecraft:visual/star_brightness");
    private static final Identifier SKY = Identifier.parse("minecraft:visual/sky_color");
    private static final Identifier FOG = Identifier.parse("minecraft:visual/fog_color");
    private static final Identifier WATER_FOG = Identifier.parse("minecraft:visual/water_fog_color");
    private static final Identifier CLOUD_HEIGHT = Identifier.parse("minecraft:visual/cloud_height");
    private static final Identifier FOG_START = Identifier.parse("minecraft:visual/fog_start_distance");
    private static final Identifier FOG_END = Identifier.parse("minecraft:visual/fog_end_distance");
    private static final Identifier SKY_LIGHT_LEVEL = Identifier.parse("minecraft:gameplay/sky_light_level");
    private static final Set<Identifier> COLOR_KEYS = Set.of(SKY, FOG, WATER_FOG);
    private static final Set<Identifier> ANGLE_KEYS = Set.of(SUN, MOON, STAR);
    private static final Set<Identifier> FLOAT_KEYS = Set.of(CLOUD_HEIGHT, FOG_START, FOG_END);
    private static final Set<Identifier> BOOL_KEYS = Set.of(
            Identifier.parse("minecraft:gameplay/can_start_raid"),
            Identifier.parse("minecraft:gameplay/water_evaporates"),
            Identifier.parse("minecraft:gameplay/respawn_anchor_works"),
            Identifier.parse("minecraft:gameplay/fast_lava"),
            Identifier.parse("minecraft:gameplay/piglins_zombify"),
            Identifier.parse("minecraft:gameplay/monsters_burn"));
    private static final Set<Identifier> ACTIVITY_KEYS = Set.of(
            Identifier.parse("minecraft:gameplay/villager_activity"),
            Identifier.parse("minecraft:gameplay/baby_villager_activity"));

    private static final Codec<JsonElement> JSON_VALUE_CODEC = Codec.PASSTHROUGH.xmap(
            d -> d.convert(JsonOps.INSTANCE).getValue(),
            e -> new Dynamic<>(JsonOps.INSTANCE, e.deepCopy()));

    private static final Codec<List<Identifier>> TIMELINES_CODEC = Codec.either(
            Identifier.CODEC.listOf(), Identifier.CODEC)
            .xmap(e -> e.map(List::copyOf, List::of), Either::left);

    public DimensionType(int minY, int height, int logicalHeight, boolean sky, boolean ceiling, double scale, float ambient) {
        this(minY, height, logicalHeight, sky, ceiling, scale, ambient, Skybox.OVERWORLD, false,
                Map.of(), List.of(), Optional.empty());
    }

    public boolean hasEndFlashes() {
        return skybox == Skybox.END;
    }

    private static int parseColor(JsonElement value, Identifier key) {
        if (value.isJsonPrimitive()) {
            var p = value.getAsJsonPrimitive();
            if (p.isString()) {
                var s = p.getAsString();
                if (!s.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException(key + " requires #RRGGBB");
                return Integer.parseInt(s.substring(1), 16);
            }
            if (p.isNumber()) {
                int c = p.getAsInt();
                if (c < 0 || c > 0xffffff) throw new IllegalArgumentException(key + " color out of range: " + c);
                return c;
            }
        }
        throw new IllegalArgumentException(key + " requires #RRGGBB or 24-bit int");
    }

    private static float parseFloat(JsonElement value, Identifier key) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            float f = value.getAsFloat();
            if (!Float.isFinite(f)) throw new IllegalArgumentException("Invalid " + key);
            return f;
        }
        throw new IllegalArgumentException(key + " requires number");
    }

    private static void validateAttribute(Identifier key, JsonElement value) {
        if (COLOR_KEYS.contains(key)) {
            parseColor(value, key);
        } else if (ANGLE_KEYS.contains(key)) {
            float angle = parseFloat(value, key);
            if (!(angle >= 0 && angle < 360)) throw new IllegalArgumentException("Invalid " + key);
        } else if (STAR_BRIGHTNESS.equals(key)) {
            float f = parseFloat(value, key);
            if (!(f >= 0 && f <= 1)) throw new IllegalArgumentException("Invalid " + key);
        } else if (SKY_LIGHT_LEVEL.equals(key)) {
            float f = parseFloat(value, key);
            if (!(f >= 0 && f <= 15)) throw new IllegalArgumentException("Invalid " + key);
        } else if (FLOAT_KEYS.contains(key)) {
            parseFloat(value, key);
        } else if (BOOL_KEYS.contains(key)) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
                throw new IllegalArgumentException(key + " requires boolean");
        } else if (ACTIVITY_KEYS.contains(key)) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                throw new IllegalArgumentException(key + " requires string");
        } else if (RegistryBootstrap.frozen()) {
            var attr = BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.getHolder(key);
            if (attr.isEmpty()) throw new IllegalArgumentException("Unsupported attributes." + key);
            attr.get().value().valueCodec().parse(JsonOps.INSTANCE, value)
                    .getOrThrow(err -> new IllegalArgumentException("Invalid attributes." + key + ": " + err));
        } else {
            throw new IllegalArgumentException("Unsupported attributes." + key);
        }
    }

    public EnvironmentAttributeMap attributeMap() {
        if (attributes.isEmpty() || !RegistryBootstrap.frozen()) return EnvironmentAttributeMap.EMPTY;
        var builder = EnvironmentAttributeMap.builder();
        for (var entry : attributes.entrySet()) {
            var attr = BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.getHolder(entry.getKey()).orElse(null);
            if (attr != null) decodeAndSet(builder, attr.value(), entry.getValue(), entry.getKey());
        }
        return builder.build();
    }

    private static <T> void decodeAndSet(EnvironmentAttributeMap.Builder builder, EnvironmentAttribute<T> attr,
                                         JsonElement value, Identifier key) {
        T decoded = attr.valueCodec().parse(JsonOps.INSTANCE, value)
                .getOrThrow(err -> new IllegalArgumentException("Invalid attributes." + key + ": " + err));
        builder.set(attr, decoded);
    }

    public DimensionEnvironment environment() {
        int skyColor = attributes.containsKey(SKY) ? parseColor(attributes.get(SKY), SKY) : -1;
        int fogColor = attributes.containsKey(FOG) ? parseColor(attributes.get(FOG), FOG) : -1;
        float sunAngle = attributes.containsKey(SUN) ? parseFloat(attributes.get(SUN), SUN)
                : (hasFixedTime && skybox == Skybox.OVERWORLD ? 0f : -1f);
        return new DimensionEnvironment(skybox.getSerializedName(), ambientLight, skyColor, fogColor, sunAngle);
    }

    public static final Codec<DimensionType> DIRECT_CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("min_y").forGetter(DimensionType::minY),
            Codec.INT.fieldOf("height").forGetter(DimensionType::height),
            Codec.INT.fieldOf("logical_height").forGetter(DimensionType::logicalHeight),
            Codec.BOOL.fieldOf("has_skylight").forGetter(DimensionType::hasSkyLight),
            Codec.BOOL.fieldOf("has_ceiling").forGetter(DimensionType::hasCeiling),
            Codec.DOUBLE.fieldOf("coordinate_scale").forGetter(DimensionType::coordinateScale),
            Codec.FLOAT.fieldOf("ambient_light").forGetter(DimensionType::ambientLight),
            Skybox.CODEC.optionalFieldOf("skybox", Skybox.OVERWORLD).forGetter(DimensionType::skybox),
            Codec.BOOL.optionalFieldOf("has_fixed_time", false).forGetter(DimensionType::hasFixedTime),
            Codec.unboundedMap(Identifier.CODEC, JSON_VALUE_CODEC)
                    .optionalFieldOf("attributes", Map.of()).forGetter(DimensionType::attributes),
            TIMELINES_CODEC.optionalFieldOf("timelines", List.of()).forGetter(DimensionType::timelines),
            Identifier.CODEC.optionalFieldOf("default_clock").forGetter(DimensionType::defaultClock)
    ).apply(i, DimensionType::new));

    public DimensionType {
        NoiseSettings.create(minY, height);
        Objects.requireNonNull(skybox, "skybox");
        var copy = new TreeMap<Identifier, JsonElement>();
        attributes.forEach((k, v) -> {
            Objects.requireNonNull(k, "attribute key");
            Objects.requireNonNull(v, "attribute value");
            validateAttribute(k, v);
            copy.put(k, v.deepCopy());
        });
        attributes = Collections.unmodifiableMap(copy);
        timelines = List.copyOf(timelines);
        defaultClock = Objects.requireNonNull(defaultClock, "defaultClock");
        if (height < 16 || logicalHeight < 0 || logicalHeight > height)
            throw new IllegalArgumentException("Invalid height or logical_height");
        if (!(coordinateScale >= 1e-5 && coordinateScale <= 3e7))
            throw new IllegalArgumentException("Invalid coordinate_scale");
        if (!(ambientLight >= 0 && ambientLight <= 1))
            throw new IllegalArgumentException("Invalid ambient_light");
    }

    public static Builder builder(int minY, int height) {
        return new Builder(minY, height);
    }

    public static final class Builder {
        private final int minY;
        private final int height;
        private int logicalHeight;
        private boolean hasSkyLight = true;
        private boolean hasCeiling = false;
        private double coordinateScale = 1.0;
        private float ambientLight = 0.0f;
        private Skybox skybox = Skybox.OVERWORLD;
        private boolean hasFixedTime = false;
        private final Map<Identifier, JsonElement> attributes = new TreeMap<>();
        private final List<Identifier> timelines = new ArrayList<>();
        private Optional<Identifier> defaultClock = Optional.empty();

        private Builder(int minY, int height) {
            this.minY = minY;
            this.height = height;
            this.logicalHeight = height;
        }

        public Builder logicalHeight(int logicalHeight) { this.logicalHeight = logicalHeight; return this; }
        public Builder hasSkyLight(boolean hasSkyLight) { this.hasSkyLight = hasSkyLight; return this; }
        public Builder hasCeiling(boolean hasCeiling) { this.hasCeiling = hasCeiling; return this; }
        public Builder coordinateScale(double coordinateScale) { this.coordinateScale = coordinateScale; return this; }
        public Builder ambientLight(float ambientLight) { this.ambientLight = ambientLight; return this; }
        public Builder skybox(Skybox skybox) { this.skybox = Objects.requireNonNull(skybox); return this; }
        public Builder hasFixedTime(boolean hasFixedTime) { this.hasFixedTime = hasFixedTime; return this; }
        public Builder attribute(Identifier key, JsonElement value) {
            this.attributes.put(Objects.requireNonNull(key), Objects.requireNonNull(value).deepCopy());
            return this;
        }
        public Builder attribute(Identifier key, String value) {
            return attribute(key, new com.google.gson.JsonPrimitive(value));
        }
        public Builder attribute(Identifier key, float value) {
            return attribute(key, new com.google.gson.JsonPrimitive(value));
        }
        public Builder attribute(Identifier key, boolean value) {
            return attribute(key, new com.google.gson.JsonPrimitive(value));
        }
        public Builder attribute(String key, String value) { return attribute(Identifier.parse(key), value); }
        public Builder attribute(String key, float value) { return attribute(Identifier.parse(key), value); }
        public Builder attribute(String key, boolean value) { return attribute(Identifier.parse(key), value); }
        public Builder timeline(Identifier timeline) { this.timelines.add(Objects.requireNonNull(timeline)); return this; }
        public Builder defaultClock(Identifier clock) { this.defaultClock = Optional.of(Objects.requireNonNull(clock)); return this; }

        public DimensionType build() {
            return new DimensionType(minY, height, logicalHeight, hasSkyLight, hasCeiling,
                    coordinateScale, ambientLight, skybox, hasFixedTime, attributes, timelines, defaultClock);
        }
    }
}
