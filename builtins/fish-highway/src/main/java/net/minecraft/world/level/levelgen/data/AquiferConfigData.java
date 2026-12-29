package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;

/** Strongly-typed bidirectional Codec data model for {@code aquifers} config in {@code noise_settings}. */
public record AquiferConfigData(
        DensityFunctionData surfaceLevel,
        DensityFunctionData barrier,
        DensityFunctionData fluidLevelFloodedness,
        DensityFunctionData fluidLevelSpread,
        DensityFunctionData lava,
        DensityFunctionData exclusion
) {
    public AquiferConfigData {
        Objects.requireNonNull(surfaceLevel, "surfaceLevel");
        Objects.requireNonNull(barrier, "barrier");
        Objects.requireNonNull(fluidLevelFloodedness, "fluidLevelFloodedness");
        Objects.requireNonNull(fluidLevelSpread, "fluidLevelSpread");
        Objects.requireNonNull(lava, "lava");
        Objects.requireNonNull(exclusion, "exclusion");
    }

    public static final Codec<AquiferConfigData> CODEC = RecordCodecBuilder.create(i -> i.group(
            DensityFunctionData.CODEC.fieldOf("surface_level").forGetter(AquiferConfigData::surfaceLevel),
            DensityFunctionData.CODEC.fieldOf("barrier").forGetter(AquiferConfigData::barrier),
            DensityFunctionData.CODEC.fieldOf("fluid_level_floodedness").forGetter(AquiferConfigData::fluidLevelFloodedness),
            DensityFunctionData.CODEC.fieldOf("fluid_level_spread").forGetter(AquiferConfigData::fluidLevelSpread),
            DensityFunctionData.CODEC.fieldOf("lava").forGetter(AquiferConfigData::lava),
            DensityFunctionData.CODEC.fieldOf("exclusion").forGetter(AquiferConfigData::exclusion)
    ).apply(i, AquiferConfigData::new));

    public JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }
}
