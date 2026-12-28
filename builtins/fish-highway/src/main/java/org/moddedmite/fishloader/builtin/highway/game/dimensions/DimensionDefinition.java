package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.FlatLevelSource;
import java.util.*;
import net.minecraft.BiomeGenBase;
import net.minecraft.Block;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StoredState;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

/** Seed-independent configuration. Registry names survive changes to runtime block and biome slots. */
public record DimensionDefinition(Identifier key, Settings settings, WorldgenPacks.SavedPack resources) {
    public static final Codec<DimensionDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1,1).fieldOf("format_version").forGetter(d -> 1),
            Identifier.CODEC.fieldOf("dimension").forGetter(DimensionDefinition::key),
            Settings.CODEC.fieldOf("settings").forGetter(DimensionDefinition::settings),
            WorldgenPacks.SavedPack.CODEC.fieldOf("resources").forGetter(DimensionDefinition::resources)
    ).apply(i,(version,key,settings,resources) -> new DimensionDefinition(key,settings,resources)));

    /** Biome keys map to named R196 projections. The palette always starts with air, rock, water and lava. */
    public record Settings(int projectionY, int generationVersion, int configVersion, WorldgenRandom.Algorithm algorithm,
                           int lavaLevel, Identifier rock, Identifier water, Identifier lava,
                           List<Identifier> extraBlocks, Map<Identifier,Identifier> biomes) {
        public Settings {
            extraBlocks = List.copyOf(extraBlocks);
            biomes = Collections.unmodifiableMap(new TreeMap<>(biomes));
        }

        public Settings(int projectionY, Map<Identifier,Identifier> biomes) {
            this(projectionY,1,1,WorldgenRandom.Algorithm.LEGACY,-64,Identifier.parse("minecraft:stone"),
                    Identifier.parse("minecraft:water"),Identifier.parse("minecraft:lava"),List.of(),biomes);
        }

        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("projection_y").forGetter(Settings::projectionY),
                Codec.INT.fieldOf("generation_version").forGetter(Settings::generationVersion),
                Codec.INT.fieldOf("config_version").forGetter(Settings::configVersion),
                Codec.STRING.xmap(WorldgenRandom.Algorithm::valueOf,WorldgenRandom.Algorithm::name)
                        .fieldOf("algorithm").forGetter(Settings::algorithm),
                Codec.INT.fieldOf("lava_level").forGetter(Settings::lavaLevel),
                Identifier.CODEC.fieldOf("rock").forGetter(Settings::rock),
                Identifier.CODEC.fieldOf("water").forGetter(Settings::water),
                Identifier.CODEC.fieldOf("lava").forGetter(Settings::lava),
                Identifier.CODEC.listOf().fieldOf("extra_blocks").forGetter(Settings::extraBlocks),
                Codec.unboundedMap(Identifier.CODEC,Identifier.CODEC).fieldOf("biomes").forGetter(Settings::biomes)
        ).apply(i,Settings::new));
    }

    public static DimensionDefinition capture(Identifier key, Settings settings, List<WorldgenPacks.Pack> packs)
            throws IOException {
        return new DimensionDefinition(key,settings,loader(new WorldgenTypes<>()).capture(packs,key));
    }

    private static BlockState state(Identifier id) {
        int slot = BlockSerialization.readId(id.toString());
        return slot==0 ? BlockState.AIR : BlockState.of(Block.blocksList[slot],0);
    }

    private static WorldgenPacks<BlockState> loader(WorldgenTypes<BlockState> types) {
        return new WorldgenPacks<>(DimensionDefinition::state,Map.of(),types,(id,props) ->
                props.isEmpty() ? state(id) : new StoredState(id.toString(),-1,props).resolve());
    }

    boolean sameConfiguration(DimensionDefinition other) {
        // DFU and JSON object iteration order is not part of generation identity.
        return CODEC.encodeStart(JsonOps.INSTANCE,this).getOrThrow()
                .equals(CODEC.encodeStart(JsonOps.INSTANCE,other).getOrThrow());
    }

    void checkUpgrade(DimensionDefinition next) throws IOException {
        if (!next.settings.biomes.entrySet().containsAll(settings.biomes.entrySet()))
            throw new IOException("Cannot remove or remap a saved biome projection for "+key);
        var type = resources.get(DIMENSION_TYPE,resources.get(LEVEL_STEM,key).type());
        var replacement = next.resources.get(DIMENSION_TYPE,next.resources.get(LEVEL_STEM,key).type());
        if (type.coordinateScale()!=replacement.coordinateScale())
            throw new IOException("Coordinate scale migration required for "+key);
    }

    DimensionManifest.Layout layout(String digest) {
        var stem = resources.get(LEVEL_STEM,key);
        var type = resources.get(DIMENSION_TYPE,stem.type());
        var noise = resources.get(SETTINGS,stem.generator().settings()).noise();
        return new DimensionManifest.Layout(new HeightRange(type.minY(),type.height()),
                new HeightRange(noise.minY(),noise.height()),type.logicalHeight(),type.hasSkyLight(),type.hasCeiling(),
                settings.projectionY,stem.generator().type().toString(),settings.generationVersion,settings.configVersion,digest);
    }

    ChunkGeneratorFactory factory(DimensionManifest.Layout layout, WorldgenTypes<BlockState> types) {
        var mapping = new HashMap<Identifier,BiomeGenBase>();
        var bases = BiomeRules.legacyBiomes();
        settings.biomes.forEach((id,projection) -> mapping.put(id,
                Objects.requireNonNull(bases.get(projection),"Unknown biome projection "+projection)));
        var rock = state(settings.rock);
        var water = state(settings.water);
        var lava = state(settings.lava);
        var palette = new ChunkTerrainBuilder.Palette<>(BlockState.AIR,water,lava,rock,rock::equals,s -> false);
        var blocks = new LinkedHashSet<>(List.of(BlockState.AIR,rock,water,lava));
        settings.extraBlocks.forEach(id -> blocks.add(state(id)));
        if (layout.generatorKey().equals("minecraft:flat")) {
            var config = resources.get(LEVEL_STEM,key).generator().config().orElseThrow().json();
            FlatLevelSource.LAYERS.parse(JsonOps.INSTANCE,config)
                    .getOrThrow().forEach(layer -> blocks.add(state(layer.block())));
        }
        var states = List.copyOf(blocks);
        return new ChunkGeneratorFactory(layout,seed -> {
            try {
                var snapshot = loader(types).restore(seed,settings.algorithm,resources);
                return snapshot.createGenerator(key,states,palette,settings.lavaLevel);
            } catch (IOException failure) {
                throw new UncheckedIOException("Cannot restore "+key,failure);
            }
        },mapping,states);
    }
}
