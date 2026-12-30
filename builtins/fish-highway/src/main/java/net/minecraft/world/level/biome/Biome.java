package net.minecraft.world.level.biome;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.BiomeGenBase;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NoiseStack;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;

public interface Biome {
    ModifiableBiomeInfo modifiableBiomeInfo();
    default ClimateSettings getModifiedClimateSettings() { return modifiableBiomeInfo().get().climateSettings(); }
    default EnvironmentAttributeMap getModifiedEnvironmentAttributes() { return modifiableBiomeInfo().get().attributes(); }
    default BiomeSpecialEffects getModifiedSpecialEffects() { return modifiableBiomeInfo().get().effects(); }
    default BiomeGenerationSettings getGenerationSettings() { return modifiableBiomeInfo().get().generationSettings(); }
    default ClimateSettings climateSettings() { return getModifiedClimateSettings(); }
    default EnvironmentAttributeMap getAttributes() { return getModifiedEnvironmentAttributes(); }
    default BiomeSpecialEffects getSpecialEffects() { return getModifiedSpecialEffects(); }

    default int getWaterColor() { return getSpecialEffects().waterColor(); }
    default float getBaseTemperature() { return climateSettings().temperature(); }
    default boolean hasPrecipitation() { return climateSettings().hasPrecipitation(); }

    record Native(BiomeGenBase biome, ModifiableBiomeInfo modifiableBiomeInfo) implements Biome {
        Native(BiomeGenBase biome) {
            this(biome, new ModifiableBiomeInfo(new ModifiableBiomeInfo.BiomeInfo(
                    new ClimateSettings(biome.hasRainfall() || biome.getEnableSnow(), biome.temperature,
                            TemperatureModifier.NONE, biome.rainfall),
                    BiomeRules.nativeAttributes(biome),
                    new BiomeSpecialEffects.Builder().waterColor(ARGB.opaque(biome.waterColorMultiplier)).build(),
                    BiomeGenerationSettings.EMPTY)));
        }
    }
    private static Native nativeBiome(Identifier id) {
        var value = BiomeRules.legacyBiomes().get(id);
        if (value == null) throw new IllegalArgumentException("Unknown native biome " + id);
        return new Native(value);
    }
    Codec<Native> NATIVE = Identifier.CODEC.xmap(Biome::nativeBiome, entry -> BiomeRules.idOf(entry.biome()))
            .fieldOf("fish:legacy_biome").codec();

    Codec<Biome> DIRECT_CODEC = Codec.either(NATIVE, WorldgenRegistries.BIOME.codec())
            .xmap(entry -> entry.map(value -> value, value -> value),
                    value -> value instanceof Native legacy ? Either.left(legacy) : Either.right((WorldgenRegistries.Biome) value));
    Codec<Biome> NETWORK_CODEC = RecordCodecBuilder.create(i -> i.group(
            ClimateSettings.CODEC.forGetter(Biome::climateSettings),
            EnvironmentAttributeMap.NETWORK_CODEC.optionalFieldOf("attributes", EnvironmentAttributeMap.EMPTY).forGetter(Biome::getAttributes),
            BiomeSpecialEffects.CODEC.fieldOf("effects").forGetter(Biome::getSpecialEffects)
    ).apply(i, (climate, attributes, effects) -> new WorldgenRegistries.Biome(climate, attributes, effects, BiomeGenerationSettings.EMPTY)));
    Codec<Holder<Biome>> CODEC = RegistryCodecs.holder(Registries.BIOME, DIRECT_CODEC);
    Codec<HolderSet<Biome>> LIST_CODEC = RegistryCodecs.holderSet(Registries.BIOME, DIRECT_CODEC);

    Noise TEMPERATURE_NOISE = new SimplexNoise(new WorldgenRandom(new LegacyRandomSource(1234L)), true);
    Noise FROZEN_TEMPERATURE_NOISE = frozenTemperatureNoise();
    Noise BIOME_INFO_NOISE = new SimplexNoise(new WorldgenRandom(new LegacyRandomSource(2345L)), true);

    private static Noise frozenTemperatureNoise() {
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(3456L));
        return NoiseStack.builder()
                .add(new SimplexNoise(random, true), 1.0, 0.14285715F)
                .add(new SimplexNoise(random, true), 0.5, 0.2857143F)
                .add(new SimplexNoise(random, true), 0.25, 0.5714286F)
                .build();
    }

    default Biome.Precipitation getPrecipitationAt(BlockPos pos, int seaLevel) {
        if (!this.hasPrecipitation()) {
            return Biome.Precipitation.NONE;
        } else {
            return this.coldEnoughToSnow(pos, seaLevel) ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
        }
    }

    private float getHeightAdjustedTemperature(BlockPos pos, int seaLevel) {
        float adjustedTemperature = this.climateSettings().temperatureModifier().modifyTemperature(pos, this.getBaseTemperature());
        int snowLevel = seaLevel + 17;
        if (pos.getY() > snowLevel) {
            float v = TEMPERATURE_NOISE.get(pos.getX() / 8.0F, pos.getZ() / 8.0F) * 8.0F;
            return adjustedTemperature - (v + pos.getY() - snowLevel) * 0.05F / 40.0F;
        } else {
            return adjustedTemperature;
        }
    }

    default boolean coldEnoughToSnow(BlockPos pos, int seaLevel) {
        return !this.warmEnoughToRain(pos, seaLevel);
    }

    default boolean warmEnoughToRain(BlockPos pos, int seaLevel) {
        return this.getHeightAdjustedTemperature(pos, seaLevel) >= 0.15F;
    }

    default boolean shouldMeltFrozenOceanIcebergSlightly(BlockPos pos, int seaLevel) {
        return this.getHeightAdjustedTemperature(pos, seaLevel) > 0.1F;
    }

    public record ClimateSettings(boolean hasPrecipitation, float temperature, Biome.TemperatureModifier temperatureModifier, float downfall) {
        public static final MapCodec<Biome.ClimateSettings> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(
                    Codec.BOOL.fieldOf("has_precipitation").forGetter(b -> b.hasPrecipitation),
                    Codec.FLOAT.fieldOf("temperature").forGetter(b -> b.temperature),
                    Biome.TemperatureModifier.CODEC
                        .optionalFieldOf("temperature_modifier", Biome.TemperatureModifier.NONE)
                        .forGetter(b -> b.temperatureModifier),
                    Codec.FLOAT.fieldOf("downfall").forGetter(b -> b.downfall)
                )
                .apply(i, Biome.ClimateSettings::new)
        );
    }

    public enum Precipitation implements StringRepresentable {
        NONE("none"),
        RAIN("rain"),
        SNOW("snow");

        public static final Codec<Biome.Precipitation> CODEC = StringRepresentable.fromEnum(Biome.Precipitation::values);
        private final String name;

        Precipitation(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }

    public enum TemperatureModifier implements StringRepresentable {
        NONE("none") {
            @Override
            public float modifyTemperature(BlockPos pos, float baseTemperature) {
                return baseTemperature;
            }
        },
        FROZEN("frozen") {
            @Override
            public float modifyTemperature(BlockPos pos, float baseTemperature) {
                double groundValueLargeVariation = Biome.FROZEN_TEMPERATURE_NOISE.get(pos.getX() * 0.05, pos.getZ() * 0.05) * 7.0F;
                double groundValueEdgeVariation = Biome.BIOME_INFO_NOISE.get(pos.getX() * 0.2, pos.getZ() * 0.2);
                double icePatches = groundValueLargeVariation + groundValueEdgeVariation;
                if (icePatches < 0.3) {
                    double groundValueSmallVariation = Biome.BIOME_INFO_NOISE.get(pos.getX() * 0.09, pos.getZ() * 0.09);
                    if (groundValueSmallVariation < 0.8) {
                        return 0.2F;
                    }
                }

                return baseTemperature;
            }
        };

        private final String name;
        /// Neo: holds the temperature override to apply
        private final TemperatureOverride delegate;
        public static final Codec<Biome.TemperatureModifier> CODEC = StringRepresentable.fromEnum(Biome.TemperatureModifier::values);

        // Neo: make non-abstract and defer to delegate modifier
        public float modifyTemperature(final BlockPos pos, final float baseTemperature) {
            return this.delegate.modifyTemperature(pos, baseTemperature);
        }

        TemperatureModifier(String name) {
            this(name, (pos, temperature) -> temperature);
        }

        TemperatureModifier(String name, TemperatureOverride delegate) {
            this.delegate = delegate;
            this.name = name;
        }

        public String getName() {
            return this.name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }


        /// Neo: functional interface representing a modifier to apply to the biome's temperature
        @FunctionalInterface
        public interface TemperatureOverride {
            float modifyTemperature(BlockPos pos, float baseTemperature);
        }
    }
}
