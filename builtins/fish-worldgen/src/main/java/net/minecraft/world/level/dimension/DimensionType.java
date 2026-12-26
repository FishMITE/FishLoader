package net.minecraft.world.level.dimension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.moddedmite.fishloader.builtin.worldgen.api.DimensionEnvironment;
import java.util.Map;
import com.mojang.datafixers.util.Either;
import net.minecraft.world.level.levelgen.NoiseSettings;

public record DimensionType(int minY, int height, int logicalHeight, boolean hasSkyLight,
                            boolean hasCeiling, double coordinateScale, float ambientLight,
                            String skybox, boolean hasFixedTime, Map<String,Either<String,Float>> attributes) {
    private static final String SUN = "minecraft:visual/sun_angle";
    private static final String SKY = "minecraft:visual/sky_color";
    private static final String FOG = "minecraft:visual/fog_color";

    public DimensionType(int minY, int height, int logicalHeight, boolean sky, boolean ceiling, double scale, float ambient) {
        this(minY,height,logicalHeight,sky,ceiling,scale,ambient,"overworld",false,Map.of());
    }

    private static int color(Map<String,Either<String,Float>> attributes, String key) {
        if (!attributes.containsKey(key)) return -1;
        var value = attributes.get(key).left().orElse("");
        if (!value.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException(key+" requires #RRGGBB");
        return Integer.parseInt(value.substring(1),16);
    }

    public DimensionEnvironment environment() {
        return new DimensionEnvironment(skybox.equals("overworld"),ambientLight,color(attributes,SKY),
                color(attributes,FOG),hasFixedTime ? attributes.get(SUN).right().orElseThrow() : -1);
    }

    public static final Codec<DimensionType> DIRECT_CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("min_y").forGetter(DimensionType::minY),
            Codec.INT.fieldOf("height").forGetter(DimensionType::height),
            Codec.INT.fieldOf("logical_height").forGetter(DimensionType::logicalHeight),
            Codec.BOOL.fieldOf("has_skylight").forGetter(DimensionType::hasSkyLight),
            Codec.BOOL.fieldOf("has_ceiling").forGetter(DimensionType::hasCeiling),
            Codec.DOUBLE.fieldOf("coordinate_scale").forGetter(DimensionType::coordinateScale),
            Codec.FLOAT.fieldOf("ambient_light").forGetter(DimensionType::ambientLight),
            Codec.STRING.optionalFieldOf("skybox","overworld").forGetter(DimensionType::skybox),
            Codec.BOOL.optionalFieldOf("has_fixed_time",false).forGetter(DimensionType::hasFixedTime),
            Codec.unboundedMap(Codec.STRING,Codec.either(Codec.STRING,Codec.FLOAT))
                    .optionalFieldOf("attributes",Map.of()).forGetter(DimensionType::attributes)
    ).apply(i,DimensionType::new));

    public DimensionType {
        NoiseSettings.create(minY,height);
        attributes = Map.copyOf(attributes);
        if (!skybox.equals("overworld") && !skybox.equals("none"))
            throw new IllegalArgumentException("Unsupported skybox "+skybox);
        for (var key : attributes.keySet())
            if (!key.equals(SUN) && !key.equals(SKY) && !key.equals(FOG))
                throw new IllegalArgumentException("Unsupported attributes."+key);
        color(attributes,SKY);
        color(attributes,FOG);
        if (hasFixedTime != attributes.containsKey(SUN))
            throw new IllegalArgumentException("has_fixed_time requires explicit "+SUN+" and vice versa");
        if (hasFixedTime) {
            float angle = attributes.get(SUN).right().orElse(-1f);
            if (!(angle >= 0 && angle < 360)) throw new IllegalArgumentException("Invalid "+SUN);
        }
        if (height < 16 || logicalHeight < 0 || logicalHeight > height)
            throw new IllegalArgumentException("Invalid height or logical_height");
        if (!(coordinateScale >= 1e-5 && coordinateScale <= 3e7))
            throw new IllegalArgumentException("Invalid coordinate_scale");
        if (!(ambientLight >= 0 && ambientLight <= 1))
            throw new IllegalArgumentException("Invalid ambient_light");
    }

    public void validateHost() {
        if (minY != 0 || height != 256 || !hasSkyLight || hasCeiling)
            throw new IllegalArgumentException("R196 requires min_y=0, height=256, skylight and no ceiling");
    }
}
