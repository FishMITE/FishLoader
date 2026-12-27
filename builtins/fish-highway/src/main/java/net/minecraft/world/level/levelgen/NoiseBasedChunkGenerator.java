package net.minecraft.world.level.levelgen;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.dimension.LevelStem;
import org.moddedmite.fishloader.builtin.worldgen.api.*;
import org.moddedmite.fishloader.builtin.worldgen.game.*;
import org.moddedmite.fishloader.builtin.worldgen.game.ChunkScheduler.Chunk;

import static org.moddedmite.fishloader.builtin.worldgen.game.WorldgenRegistries.*;

/** A bound LevelStem. Only a bounded cache of undecorated sections survives a request. */
public final class NoiseBasedChunkGenerator<S> implements ChunkSource<S,Identifier> {
    private final WorldgenPacks.Snapshot<S> snapshot;
    private final LevelStem.Generator generator;
    private final double scale;
    private final DimensionEnvironment environment;
    @Override public DimensionEnvironment environment() { return environment; }
    @Override public double coordinateScale() { return scale; }
    private final ChunkTerrainBuilder.Palette<S> palette;
    private final List<S> states;
    private final int lavaLevel, projectionY;
    private final BiomeManager<Identifier> manager;
    private final Set<Identifier> biomes;
    private final TerrainCache<S> cache = new TerrainCache<>();
    private boolean generating;
    public record Metrics(long nanos, int computedChunks, int cachedChunks, int sections, int structureReferences) {}
    private Metrics last;

    public NoiseBasedChunkGenerator(WorldgenPacks.Snapshot<S> snapshot, Identifier dimension,
                                    List<S> states, ChunkTerrainBuilder.Palette<S> palette, int lavaLevel) {
        this.snapshot = snapshot;
        var stem = snapshot.lookup().registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
        generator = stem.generator();
        var type = snapshot.lookup().registryOrThrow(DIMENSION_TYPE.key()).getValueOrThrow(stem.type());
        scale = type.coordinateScale();
        environment = type.environment();
        this.states = List.copyOf(states);
        this.palette = palette;
        if (!this.states.getFirst().equals(palette.air())) throw new IllegalArgumentException("Palette must start with air");
        this.lavaLevel = lavaLevel;
        var settings = snapshot.settings(generator.settings());
        projectionY = Math.clamp(settings.settings().seaLevel(),heights().minY(),heights().endY()-1);
        var source = snapshot.biomes().decode(generator.biomeSource().json().getAsJsonObject(),
                settings.router().createClimateSampler());
        if (source instanceof FixedBiomeSource<Identifier> fixed) biomes = Set.of(fixed.biome());
        else if (source instanceof MultiNoiseBiomeSource<Identifier> multi) {
            var keys = new HashSet<Identifier>();
            multi.parameters().values().forEach(entry -> keys.add(entry.getSecond()));
            biomes = Set.copyOf(keys);
        } else throw new IllegalArgumentException("Unsupported biome source "+source);
        manager = new BiomeManager<>(source,BiomeManager.obfuscateSeed(snapshot.densities().randomState().seed()));
    }

    public HeightRange heights() { return snapshot.settings(generator.settings()).heights(); }
    public Set<Identifier> biomes() { return biomes; }
    public Identifier biome(int x,int z) { return manager.getBiome(x,projectionY,z); }
    public Optional<Metrics> lastGeneration() { return Optional.ofNullable(last); }

    public synchronized void generate(int cx, int cz, Writer<S> writer) {
        if (generating) throw new IllegalStateException("Recursive chunk generation");
        generating = true;
        try {
            long start = System.nanoTime();
            var range = heights();
            var region = new MemoryRegion<>(range,cx,cz,2,2,states);
            var pipeline = snapshot.pipeline(generator.settings(),generator.biomeSource().json().getAsJsonObject(),
                    region,palette,lavaLevel);
            var target = new Chunk(cx,cz);
            pipeline.finishTarget(target,cache);
            for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                for (int y=range.minY();y<range.endY();y++) {
                    S state = region.get(cx*16+x,y,cz*16+z);
                    if (!palette.air().equals(state)) writer.set(x,y,z,state);
                }
            pipeline.writeReferences(target, writer);
            last = new Metrics(System.nanoTime()-start,pipeline.cacheStats().terrainChunks(),cache.size(),
                    region.allocatedSections(),pipeline.references(target).size());
        } finally {
            generating = false;
        }
    }
}
