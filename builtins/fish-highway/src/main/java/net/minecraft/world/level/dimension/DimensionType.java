package net.minecraft.world.level.dimension;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.timeline.Timeline;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.util.ARGB;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import net.minecraft.world.level.levelgen.NoiseSettings;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;

public record DimensionType(int minY, int height, int logicalHeight, boolean hasSkyLight,
                            boolean hasCeiling, double coordinateScale, float ambientLight,
                            Skybox skybox, boolean hasFixedTime,
                            EnvironmentAttributeMap attributes,
                            Either<TagKey<Timeline>, List<Identifier>> timelines,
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

    // Dimension definitions load before reloadable timelines. Resolve the tag against each new snapshot.
    private static final Codec<Either<TagKey<Timeline>, List<Identifier>>> TIMELINES_CODEC = Codec.either(
            TagKey.hashedCodec(Registries.TIMELINE), Codec.either(Identifier.CODEC.listOf(), Identifier.CODEC)
                    .xmap(e -> e.map(List::copyOf, List::of), Either::left));

    public DimensionType(int minY, int height, int logicalHeight, boolean sky, boolean ceiling, double scale, float ambient) {
        this(minY, height, logicalHeight, sky, ceiling, scale, ambient, Skybox.OVERWORLD, false,
                EnvironmentAttributeMap.EMPTY, Either.right(List.of()), Optional.empty());
    }

    public boolean hasEndFlashes() {
        return skybox == Skybox.END;
    }

    // Static projection for the R196 renderer. Runtime queries use all environment layers.
    public DimensionEnvironment environment() {
        int skyColor = color(EnvironmentAttributes.SKY_COLOR);
        int fogColor = color(EnvironmentAttributes.FOG_COLOR);
        float sunAngle = attributes.contains(EnvironmentAttributes.SUN_ANGLE)
                ? attributes.applyModifier(EnvironmentAttributes.SUN_ANGLE, 0f)
                : (hasFixedTime && skybox == Skybox.OVERWORLD ? 0f : -1f);
        if (attributes.contains(EnvironmentAttributes.SUN_ANGLE)) sunAngle = (sunAngle % 360f + 360f) % 360f;
        return new DimensionEnvironment(skybox.getSerializedName(), ambientLight, skyColor, fogColor, sunAngle);
    }

    private int color(EnvironmentAttribute<org.joml.Vector3fc> key) {
        return attributes.contains(key) ? ARGB.transparent(ARGB.colorFromVector3f(
                attributes.applyModifier(key, key.defaultValue()))) : -1;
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
            EnvironmentAttributeMap.CODEC.optionalFieldOf("attributes", EnvironmentAttributeMap.EMPTY).forGetter(DimensionType::attributes),
            TIMELINES_CODEC.optionalFieldOf("timelines", Either.right(List.of())).forGetter(DimensionType::timelines),
            Identifier.CODEC.optionalFieldOf("default_clock").forGetter(DimensionType::defaultClock)
    ).apply(i, DimensionType::new));

    public DimensionType {
        NoiseSettings.create(minY, height);
        Objects.requireNonNull(skybox, "skybox");
        Objects.requireNonNull(attributes, "attributes");
        var spawns = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        if (attributes.contains(spawns))
            BiomeRules.validateSpawns(attributes.applyModifier(spawns, spawns.defaultValue()));
        timelines = timelines.mapRight(List::copyOf);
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
        private EnvironmentAttributeMap attributes = EnvironmentAttributeMap.EMPTY;
        private TagKey<Timeline> timelineTag;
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
        public Builder attributes(EnvironmentAttributeMap attributes) {
            this.attributes = Objects.requireNonNull(attributes);
            return this;
        }
        public Builder timeline(Identifier timeline) {
            if (timelineTag != null) throw new IllegalStateException("Already using a timeline tag");
            timelines.add(Objects.requireNonNull(timeline));
            return this;
        }
        public Builder timelines(TagKey<Timeline> tag) {
            if (!timelines.isEmpty()) throw new IllegalStateException("Already using explicit timelines");
            timelineTag = Objects.requireNonNull(tag);
            return this;
        }
        public Builder defaultClock(Identifier clock) { this.defaultClock = Optional.of(Objects.requireNonNull(clock)); return this; }

        public DimensionType build() {
            return new DimensionType(minY, height, logicalHeight, hasSkyLight, hasCeiling,
                    coordinateScale, ambientLight, skybox, hasFixedTime, attributes,
                    timelineTag == null ? Either.right(timelines) : Either.left(timelineTag), defaultClock);
        }
    }
}
