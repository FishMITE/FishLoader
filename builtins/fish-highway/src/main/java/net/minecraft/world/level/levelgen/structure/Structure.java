package net.minecraft.world.level.levelgen.structure;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.core.HolderSet;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;

public interface Structure {
    enum Native implements Structure {
        SWAMP_HUT
    }
    Codec<Native> NATIVE = Codec.STRING.comapFlatMap(
            name -> "swamp_hut".equals(name) ? com.mojang.serialization.DataResult.success(Native.SWAMP_HUT)
                    : com.mojang.serialization.DataResult.error(() -> "Unknown native structure " + name),
            value -> "swamp_hut").fieldOf("fish:legacy_structure").codec();

    Codec<Structure> DIRECT_CODEC = Codec.either(NATIVE, WorldgenRegistries.STRUCTURE.codec())
            .xmap(entry -> entry.map(value -> value, value -> value),
                    value -> value instanceof Native legacy ? Either.left(legacy) : Either.right((WorldgenRegistries.Structure) value));
    Codec<Holder<Structure>> CODEC = RegistryCodecs.holder(Registries.STRUCTURE, DIRECT_CODEC);

    public record StructureSettings(
        HolderSet<Biome> biomes, Map<MobCategory, StructureSpawnOverride> spawnOverrides, GenerationStep.Decoration step, TerrainAdjustment terrainAdaptation
    ) {
        private static final Structure.StructureSettings DEFAULT = new Structure.StructureSettings(
            HolderSet.empty(), Map.of(), GenerationStep.Decoration.SURFACE_STRUCTURES, TerrainAdjustment.NONE
        );
        public static final MapCodec<Structure.StructureSettings> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(
                    RegistryCodecs.holderSet(Registries.BIOME).fieldOf("biomes").forGetter(Structure.StructureSettings::biomes),
                    Codec.simpleMap(MobCategory.CODEC, StructureSpawnOverride.CODEC, StringRepresentable.keys(MobCategory.values()))
                        .fieldOf("spawn_overrides")
                        .forGetter(Structure.StructureSettings::spawnOverrides),
                    GenerationStep.Decoration.CODEC.fieldOf("step").forGetter(Structure.StructureSettings::step),
                    TerrainAdjustment.CODEC
                        .optionalFieldOf("terrain_adaptation", DEFAULT.terrainAdaptation)
                        .forGetter(Structure.StructureSettings::terrainAdaptation)
                )
                .apply(i, Structure.StructureSettings::new)
        );

        public StructureSettings(HolderSet<Biome> biomes) {
            this(biomes, DEFAULT.spawnOverrides, DEFAULT.step, DEFAULT.terrainAdaptation);
        }

        public static class Builder {
            private final HolderSet<Biome> biomes;
            private Map<MobCategory, StructureSpawnOverride> spawnOverrides;
            private GenerationStep.Decoration step;
            private TerrainAdjustment terrainAdaption;

            public Builder(HolderSet<Biome> biomes) {
                this.spawnOverrides = Structure.StructureSettings.DEFAULT.spawnOverrides;
                this.step = Structure.StructureSettings.DEFAULT.step;
                this.terrainAdaption = Structure.StructureSettings.DEFAULT.terrainAdaptation;
                this.biomes = biomes;
            }

            public Structure.StructureSettings.Builder spawnOverrides(Map<MobCategory, StructureSpawnOverride> spawnOverrides) {
                this.spawnOverrides = spawnOverrides;
                return this;
            }

            public Structure.StructureSettings.Builder generationStep(GenerationStep.Decoration step) {
                this.step = step;
                return this;
            }

            public Structure.StructureSettings.Builder terrainAdapation(TerrainAdjustment terrainAdaption) {
                this.terrainAdaption = terrainAdaption;
                return this;
            }

            public Structure.StructureSettings build() {
                return new Structure.StructureSettings(this.biomes, this.spawnOverrides, this.step, this.terrainAdaption);
            }
        }
    }
}
