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
        return new DimensionDefinition(key, settings, loader(Dimensions.worldgenTypes(), null).capture(packs, key));
    }

    private static BlockState resolveState(Identifier id, Map<String, String> properties) {
        int slot = BlockSerialization.readId(id.toString());
        if (slot == 0) {
            if (!properties.isEmpty()) throw new IllegalArgumentException("Air cannot have properties");
            return BlockState.AIR;
        }
        Block block = Block.blocksList[slot];
        var definition = net.minecraft.world.level.block.state.StateDefinition.forBlock(block);
        // R196 native blocks without a state definition use metadata zero.
        BlockState state = definition == null ? BlockState.of(block,0)
                : ((net.minecraft.world.level.block.state.BlockStateAccess) block).defaultBlockState();
        if (properties.isEmpty()) return state;
        if (definition == null || definition.getProperties().isEmpty()) {
            throw new IllegalArgumentException("Block " + id + " has no properties");
        }
        for (var entry : properties.entrySet()) {
            net.minecraft.world.level.block.state.properties.Property<?> matched = null;
            for (var prop : definition.getProperties()) {
                if (prop.getName().equals(entry.getKey())) {
                    matched = prop;
                    break;
                }
            }
            if (matched == null) throw new IllegalArgumentException("Unknown property " + id + "." + entry.getKey());
            state = applyProperty(state, matched, entry.getValue(), id);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState applyProperty(
            BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property,
            String rawValue, Identifier id) {
        var value = property.getValue(rawValue).orElseThrow(() ->
                new IllegalArgumentException("Invalid property " + id + "." + property.getName() + "=" + rawValue));
        return state.setValue(property, value);
    }

    private static BlockState state(Identifier id) {
        return resolveState(id, Map.of());
    }

    private static final net.minecraft.world.level.levelgen.placement.PlacementContext.BlockInfo<BlockState> BLOCK_INFO =
            new net.minecraft.world.level.levelgen.placement.PlacementContext.BlockInfo<>(
                    BlockState::isAir,
                    s -> !s.isAir() && s.getBlock().blockMaterial.isSolid(),
                    s -> !s.isAir() && !s.getFluidState().isEmpty(),
                    s -> s.isAir() || s.getBlock().blockMaterial.isReplaceable(),
                    s -> !s.isAir() && net.minecraft.resources.Identifier.withDefaultNamespace("bedrock").equals(
                            net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock())),
                    (tagId, s) -> !s.isAir() && s.is(net.minecraft.tags.TagKey.create(
                            net.minecraft.core.registries.Registries.BLOCK, tagId)));

    private static WorldgenPacks<BlockState> loader(WorldgenTypes<BlockState> types, Set<BlockState> collector) {
        return new WorldgenPacks<>(
                id -> {
                    var resolved = resolveState(id, Map.of());
                    if (collector != null) collector.add(resolved);
                    return resolved;
                },
                Map.of(),
                types,
                (id, props) -> {
                    var resolved = resolveState(id, props);
                    if (collector != null) collector.add(resolved);
                    return resolved;
                }).withBlockInfo(BLOCK_INFO);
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
        var baseBlocks = new LinkedHashSet<>(List.of(BlockState.AIR, rock, water, lava));
        settings.extraBlocks.forEach(id -> baseBlocks.add(state(id)));
        if (layout.generatorKey().equals("minecraft:flat")) {
            var config = resources.get(LEVEL_STEM, key).generator().config().orElseThrow().json();
            FlatLevelSource.LAYERS.parse(JsonOps.INSTANCE, config)
                    .getOrThrow().forEach(layer -> baseBlocks.add(resolveState(layer.block(), layer.properties())));
        }
        var stem = resources.get(LEVEL_STEM, key);
        var dimensionType = resources.get(DIMENSION_TYPE, stem.type());
        return new ChunkGeneratorFactory(layout, seed -> {
            try {
                var collected = new LinkedHashSet<>(baseBlocks);
                var snapshot = loader(types, collected).restore(seed, settings.algorithm, resources);
                var boundStates = List.copyOf(collected);
                var generator = snapshot.createGenerator(key, boundStates, palette, settings.lavaLevel);
                return new ChunkGeneratorFactory.Bound(generator, boundStates);
            } catch (IOException failure) {
                throw new UncheckedIOException("Cannot restore " + key, failure);
            }
        }, mapping, List.copyOf(baseBlocks), dimensionType, stem.seedOverride());
    }
}
