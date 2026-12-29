package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;

/** Strongly-typed bidirectional Codec data model for {@code noise_router}. */
public record NoiseRouterData(
        DensityFunctionData temperature,
        DensityFunctionData vegetation,
        DensityFunctionData continents,
        DensityFunctionData erosion,
        DensityFunctionData depth,
        DensityFunctionData ridges,
        DensityFunctionData chunkSurfaceLevel,
        DensityFunctionData finalDensity
) {
    public NoiseRouterData {
        Objects.requireNonNull(temperature, "temperature");
        Objects.requireNonNull(vegetation, "vegetation");
        Objects.requireNonNull(continents, "continents");
        Objects.requireNonNull(erosion, "erosion");
        Objects.requireNonNull(depth, "depth");
        Objects.requireNonNull(ridges, "ridges");
        Objects.requireNonNull(chunkSurfaceLevel, "chunkSurfaceLevel");
        Objects.requireNonNull(finalDensity, "finalDensity");
    }

    public static final Codec<NoiseRouterData> CODEC = RecordCodecBuilder.create(i -> i.group(
            DensityFunctionData.CODEC.fieldOf("temperature").forGetter(NoiseRouterData::temperature),
            DensityFunctionData.CODEC.fieldOf("vegetation").forGetter(NoiseRouterData::vegetation),
            DensityFunctionData.CODEC.fieldOf("continents").forGetter(NoiseRouterData::continents),
            DensityFunctionData.CODEC.fieldOf("erosion").forGetter(NoiseRouterData::erosion),
            DensityFunctionData.CODEC.fieldOf("depth").forGetter(NoiseRouterData::depth),
            DensityFunctionData.CODEC.fieldOf("ridges").forGetter(NoiseRouterData::ridges),
            DensityFunctionData.CODEC.fieldOf("chunk_surface_level").forGetter(NoiseRouterData::chunkSurfaceLevel),
            DensityFunctionData.CODEC.fieldOf("final_density").forGetter(NoiseRouterData::finalDensity)
    ).apply(i, NoiseRouterData::new));

    public JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private static final DensityFunctionData ZERO = DensityFunctionData.constant(0);
        private DensityFunctionData temperature = ZERO;
        private DensityFunctionData vegetation = ZERO;
        private DensityFunctionData continents = ZERO;
        private DensityFunctionData erosion = ZERO;
        private DensityFunctionData depth = ZERO;
        private DensityFunctionData ridges = ZERO;
        private DensityFunctionData chunkSurfaceLevel = ZERO;
        private DensityFunctionData finalDensity = ZERO;

        public Builder temperature(DensityFunctionData v) { this.temperature = Objects.requireNonNull(v); return this; }
        public Builder vegetation(DensityFunctionData v) { this.vegetation = Objects.requireNonNull(v); return this; }
        public Builder continents(DensityFunctionData v) { this.continents = Objects.requireNonNull(v); return this; }
        public Builder erosion(DensityFunctionData v) { this.erosion = Objects.requireNonNull(v); return this; }
        public Builder depth(DensityFunctionData v) { this.depth = Objects.requireNonNull(v); return this; }
        public Builder ridges(DensityFunctionData v) { this.ridges = Objects.requireNonNull(v); return this; }
        public Builder chunkSurfaceLevel(DensityFunctionData v) { this.chunkSurfaceLevel = Objects.requireNonNull(v); return this; }
        public Builder chunkSurfaceLevel(float v) { return chunkSurfaceLevel(DensityFunctionData.constant(v)); }
        public Builder finalDensity(DensityFunctionData v) { this.finalDensity = Objects.requireNonNull(v); return this; }
        public Builder finalDensity(float v) { return finalDensity(DensityFunctionData.constant(v)); }

        public NoiseRouterData build() {
            return new NoiseRouterData(temperature, vegetation, continents, erosion, depth, ridges, chunkSurfaceLevel, finalDensity);
        }
    }
}
