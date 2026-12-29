package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.NBTTagCompound;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.FeatureTypes;
import net.minecraft.world.level.levelgen.placement.PlacementModifierTypes;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain.MaterialConditionTypes;

/** Per-loader codec registrations. Construction of WorldgenPacks freezes all nine tables. */
public final class WorldgenTypes<S> {
    /** Thrown when a pack or saved snapshot references an unregistered worldgen codec. */
    public static final class MissingCodecException extends IllegalArgumentException {
        private final String category;
        private final Identifier id;

        public MissingCodecException(String category, Identifier id) {
            super("Missing " + category + " codec " + id);
            this.category = category;
            this.id = id;
        }

        public String category() { return category; }
        public Identifier id() { return id; }
    }

    public interface Carver {
        MapCodec<? extends Carver> codec();
        WorldCarver compile();
    }
    public interface Placement {
        MapCodec<? extends Placement> codec();
        StructurePlacement compile(long seed);
    }
    public record Context<S>(long seed, HeightRange physical, HeightRange generation,
                             BiomeLibrary.BiomeSource biomes, Function<Identifier,S> states) {}
    public interface Generator<S> {
        MapCodec<? extends Generator<S>> codec();
        ChunkGenerator<S,Identifier,NBTTagCompound> compile(Context<S> context);
    }

    public final DensityTypes densities;
    public final BiomeLibrary.Types biomes;
    public final MaterialConditionTypes conditions;
    public final FeatureTypes<S> features;
    public final PlacementModifierTypes<S> modifiers;
    public final StructureProcessorTypes<S> processors;
    public final InlineTypes<Carver> carvers = new InlineTypes<>("carver",
            Set.of("minecraft:cave","minecraft:canyon"),Carver::codec);
    public final InlineTypes<Placement> placements = new InlineTypes<>("structure placement",
            Set.of("minecraft:origin","minecraft:dimension_origin","minecraft:random_spread","minecraft:concentric_rings"),Placement::codec);
    public final InlineTypes<Generator<S>> generators = new InlineTypes<>("chunk generator",
            Set.of("minecraft:noise","minecraft:flat"),Generator::codec);

    public WorldgenTypes() {
        this(new DensityTypes(),new BiomeLibrary.Types(),new MaterialConditionTypes(),
                new FeatureTypes<>(),new PlacementModifierTypes<>(),new StructureProcessorTypes<>());
    }

    WorldgenTypes(DensityTypes densities,BiomeLibrary.Types biomes,MaterialConditionTypes conditions,
                  FeatureTypes<S> features,PlacementModifierTypes<S> modifiers,StructureProcessorTypes<S> processors) {
        this.densities = densities;
        this.biomes = biomes;
        this.conditions = conditions;
        this.features = features;
        this.modifiers = modifiers;
        this.processors = processors;
    }
}
