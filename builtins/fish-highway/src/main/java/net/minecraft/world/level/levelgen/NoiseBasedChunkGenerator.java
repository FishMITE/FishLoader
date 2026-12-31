package net.minecraft.world.level.levelgen;

import net.minecraft.world.level.dimension.LevelStem;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.PreparedTerrain;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainCache;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainWork;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.biome.NoiseBiomeChunk;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

/** A bound LevelStem. Only a bounded cache of undecorated sections survives a request. */
public final class NoiseBasedChunkGenerator<S,T> implements ChunkGenerator<S,Identifier,T> {
    private final WorldgenPacks.Snapshot<S> snapshot;
    private final BiomeLibrary.BiomeSource biomeSource;
    private final HeightRange generation;
    private final Identifier dimension;
    private final HeightRange physical;
    private final boolean skylight;
    public boolean hasSkyLight() { return skylight; }
    public long seed() { return snapshot.densities().randomState().seed(); }
    private final double scale;
    private final DimensionEnvironment environment;
    @Override public DimensionEnvironment environment() { return environment; }
    @Override public double coordinateScale() { return scale; }
    private final ChunkTerrainBuilder.Palette<S> palette;
    private final List<S> states;
    private final int lavaLevel;
    private final NoiseBiomeResolver<Identifier> resolver;
    private final Set<Identifier> biomes;
    private final TerrainCache<S> cache = new TerrainCache<>();
    private final boolean disableMobGeneration;
    private final int seaLevel;

    @Override public int getSeaLevel() { return seaLevel; }

    @Override
    public void spawnOriginalMobs(int chunkX, int chunkZ, java.util.function.LongConsumer schedule) {
        if (!disableMobGeneration) {
            var random = new WorldgenRandom(new LegacyRandomSource(0));
            schedule.accept(random.setDecorationSeed(seed(), chunkX * 16, chunkZ * 16));
        }
    }

    private boolean generating;
    public record Metrics(long nanos, int computedChunks, int cachedChunks, int sections, int structureReferences, long cachedBytes) {}
    private Metrics last;

    public NoiseBasedChunkGenerator(WorldgenPacks.Snapshot<S> snapshot, Identifier dimension,
                                    List<S> states, ChunkTerrainBuilder.Palette<S> palette, int lavaLevel) {
        this.snapshot = snapshot;
        var stem = snapshot.lookup().registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
        if (!(stem.generator() instanceof LevelStem.Configured generator) || !generator.type().equals(LevelStem.NOISE))
            throw new IllegalArgumentException("Not a noise dimension "+dimension);
        var type = snapshot.lookup().registryOrThrow(DIMENSION_TYPE.key()).getValueOrThrow(stem.type());
        this.dimension = dimension;
        physical = new HeightRange(type.minY(),type.height());
        skylight = type.hasSkyLight();
        scale = type.coordinateScale();
        environment = type.environment();
        this.states = List.copyOf(states);
        this.palette = palette;
        if (!this.states.getFirst().equals(palette.air())) throw new IllegalArgumentException("Palette must start with air");
        this.lavaLevel = lavaLevel;
        var settings = snapshot.settings(generator.settings());
        generation = settings.heights();
        seaLevel = settings.settings().seaLevel();
        disableMobGeneration = settings.settings().disableMobGeneration();
        biomeSource = snapshot.biomes().decode(generator.biomeSource().toJson());
        biomes = biomeSource.possibleBiomes();
        resolver = new NoiseBiomeChunk<>(physical,biomeSource.createResolver(settings.router().createClimateSampler()));
    }

    public HeightRange getHeightAccessor() { return physical; }
    public BiomeLibrary.BiomeSource getBiomeSource() { return biomeSource; }
    public HeightRange getHeightAccessorForGeneration() { return generation; }
    public Identifier getNoiseBiome(int x, int y, int z) { return resolver.getNoiseBiome(x,y,z); }
    public Set<Identifier> possibleBiomes() { return biomes; }
    public Optional<Metrics> lastGeneration() { return Optional.ofNullable(last); }

    @Override
    public List<org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData> createStructures(int cx,int cz) {
        if (snapshot.structures(dimension).stream().noneMatch(set -> set.placement().isStructureChunk(seed(),cx,cz)))
            return List.of();
        var region = new MemoryRegion<>(physical,cx,cz,2,2,states);
        return snapshot.pipeline(dimension,region,palette,lavaLevel).createStructures(cx,cz).stream()
                .map(start -> start.data(dimension.toString())).toList();
    }

    public Optional<TerrainWork<Integer>> prefetchWork(Identifier key, List<?> hostStates) {
        if (!dimension.equals(key) || !states.equals(hostStates)) return Optional.empty();
        var generator = (LevelStem.Configured) snapshot.lookup().registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension).generator();
        var type = generator.biomeSource().toJson().get("type");
        if (type==null || !Identifier.parse(type.getAsString()).equals(Identifier.parse("minecraft:fixed")))
            return Optional.empty();
        return TerrainWork.detached(dimension,snapshot.pipelineInput(dimension),states,palette,lavaLevel);
    }

    private record Computation(PreparedTerrain terrain, int computedChunks, int sections, int references) {}

    private Computation prepare(Chunk target) {
        var region = new MemoryRegion<>(physical,target.x(),target.z(),2,2,states);
        var pipeline = snapshot.pipeline(dimension,region,palette,lavaLevel);
        var terrain = pipeline.prepareTerrain(target,dimension.toString(),cache);
        return new Computation(terrain,pipeline.computedChunks(),region.allocatedSections(),
                pipeline.references(target).size());
    }

    public synchronized void buildTerrain(int cx, int cz, ChunkAccess<S,T> writer) {
        if (generating) throw new IllegalStateException("Recursive chunk generation");
        generating = true;
        try {
            long start = System.nanoTime();
            var target = new Chunk(cx,cz);
            var result = prepare(target);
            result.terrain().write(target,physical,states,writer);
            last = new Metrics(System.nanoTime()-start,result.computedChunks(),cache.size(),
                    result.sections(),result.references(),cache.estimatedBytes());
        } finally {
            generating = false;
        }
    }
}
