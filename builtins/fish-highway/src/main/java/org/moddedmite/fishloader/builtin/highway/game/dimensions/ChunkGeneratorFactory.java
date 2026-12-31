package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainWork;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.biome.BiomeManager;
import java.util.function.LongFunction;
import net.minecraft.*;
import net.minecraft.world.level.biome.NoiseBiomeChunk;

/** Per-save factory. The provider and chunk manager share the same seed-bound generator. */
public final class ChunkGeneratorFactory {
    record Bound(ChunkGenerator<BlockState,Identifier,NBTTagCompound> generator, List<BlockState> states) {}

    private final LongFunction<Bound> bind;
    private final Map<Identifier,BiomeGenBase> mapping;
    private final DimensionManifest.Layout layout;
    private final net.minecraft.world.level.dimension.DimensionType dimensionType;
    private final Optional<Long> seedOverride;
    private final List<BlockState> states;
    private List<BlockState> activeStates;
    private ChunkGenerator<BlockState,Identifier,NBTTagCompound> source;
    private BiomeManager<Identifier> biomes;
    private long worldSeed;
    private long seed;
    private Set<Identifier> readableBiomes;

    public ChunkGeneratorFactory(DimensionManifest.Layout layout,
            LongFunction<? extends ChunkGenerator<BlockState,Identifier,NBTTagCompound>> bind,
            Map<Identifier,BiomeGenBase> mapping,List<BlockState> states) {
        this.layout = Objects.requireNonNull(layout);
        this.dimensionType = null;
        this.seedOverride = Optional.empty();
        var defaultStates = List.copyOf(states);
        if (defaultStates.isEmpty() || !defaultStates.getFirst().isAir())
            throw new IllegalArgumentException("Default state must be air");
        this.states = defaultStates;
        this.bind = seed -> new Bound(Objects.requireNonNull(bind.apply(seed)), defaultStates);
        this.mapping = Map.copyOf(mapping);
    }

    ChunkGeneratorFactory(DimensionManifest.Layout layout, LongFunction<Bound> bind,
            Map<Identifier,BiomeGenBase> mapping, List<BlockState> baseStates, boolean dynamicPalette) {
        this(layout, bind, mapping, baseStates, null, Optional.empty());
    }

    ChunkGeneratorFactory(DimensionManifest.Layout layout, LongFunction<Bound> bind,
            Map<Identifier,BiomeGenBase> mapping, List<BlockState> baseStates,
            net.minecraft.world.level.dimension.DimensionType dimensionType, Optional<Long> seedOverride) {
        this.layout = Objects.requireNonNull(layout);
        this.dimensionType = dimensionType;
        this.seedOverride = Objects.requireNonNull(seedOverride, "seedOverride");
        this.bind = Objects.requireNonNull(bind);
        this.mapping = Map.copyOf(mapping);
        this.states = List.copyOf(baseStates);
        if (this.states.isEmpty() || !this.states.getFirst().isAir())
            throw new IllegalArgumentException("Default state must be air");
    }

    public DimensionManifest.Layout layout() { return layout; }
    net.minecraft.world.level.dimension.DimensionType dimensionType() { return dimensionType; }
    SortedMap<Identifier,Integer> projections() {
        var result = new TreeMap<Identifier,Integer>();
        for (var key : readableBiomes) result.put(key,mapping.get(key).biomeID);
        return result;
    }

    boolean acceptsBiome(Identifier key) { return readableBiomes.contains(key); }

    void bind(long hostSeed, boolean hasHistory) {
        if (source != null) throw new IllegalStateException("Generator already bound");
        this.worldSeed = hostSeed;
        this.seed = seedOverride.orElse(hostSeed);
        var bound = Objects.requireNonNull(bind.apply(seed));
        var next = Objects.requireNonNull(bound.generator());
        var boundStates = List.copyOf(Objects.requireNonNull(bound.states()));
        if (boundStates.isEmpty() || !boundStates.getFirst().isAir())
            throw new IllegalArgumentException("Default state must be air");
        if (next instanceof NoiseBasedChunkGenerator<?,?> noise &&
                (noise.seed()!=seed || noise.hasSkyLight()!=layout.hasSkyLight()))
            throw new IllegalArgumentException("Wrong generator seed or skylight");
        if (!next.getHeightAccessor().equals(layout.physical()) ||
                !next.getHeightAccessorForGeneration().equals(layout.generation()))
            throw new IllegalArgumentException("Generator layout mismatch");
        // A saved biome may cease to be generated, but its projection must stay usable on disk and on the wire.
        if (!mapping.keySet().containsAll(next.possibleBiomes())) throw new IllegalArgumentException("Missing biome mapping");
        readableBiomes = hasHistory ? mapping.keySet() : Set.copyOf(next.possibleBiomes());
        for (var key : readableBiomes) {
            var biome = mapping.get(key);
            if (biome == null || biome.biomeID < 0 || biome.biomeID >= 255 ||
                    BiomeGenBase.biomeList[biome.biomeID] != biome)
                throw new IllegalArgumentException("Missing or invalid R196 biome mapping for "+key);
        }
        biomes = new BiomeManager<>(new NoiseBiomeChunk<>(layout.physical(),next::getNoiseBiome),
                BiomeManager.obfuscateSeed(seed));
        activeStates = boundStates;
        source = next;
    }

    Optional<TerrainWork<Integer>> prefetchWork(Identifier key) {
        return source instanceof NoiseBasedChunkGenerator<?,?> noise ? noise.prefetchWork(key,activeStates) : Optional.empty();
    }

    void close() {
        source = null;
        activeStates = null;
        readableBiomes = null;
        biomes = null;
    }

    DimensionEnvironment environment() { return source.environment(); }
    int getSeaLevel() { return source.getSeaLevel(); }
    double coordinateScale() { return source.coordinateScale(); }

    Identifier biomeAt(World world, int x, int y, int z) {
        return Dimensions.getBiome(world, x, y, z).orElseGet(() -> biomes.getBiome(x, y, z));
    }

    BiomeGenBase nativeBiome(Identifier id) { return mapping.get(id); }

    WorldChunkManager biomes(World world) {
        var manager = Objects.requireNonNull(biomes);
        return new ProjectedBiomes((x,z) -> manager.getBiome(x,layout.projectionY(),z), mapping);
    }

    IChunkProvider chunks(World world) {
        if (worldSeed != world.getSeed()) throw new IllegalStateException("Different world seed");
        var generator = Objects.requireNonNull(source);
        var owner = Thread.currentThread();
        return new IChunkProvider() {
            // ChunkProviderServer owns the loaded chunk map and Anvil storage.
            @Override public boolean chunkExists(int x,int z) { return true; }
            @Override public Chunk loadChunk(int x,int z) { return provideChunk(x,z); }
            @Override public Chunk getChunkIfItExists(int x,int z) { return null; }
            @Override public int getLoadedChunkCount() { return 0; }
            @Override public boolean saveChunks(boolean all,IProgressUpdate progress) { return true; }
            @Override public boolean canSave() { return true; }
            @Override public void saveExtraData() {}
            @Override public boolean unloadQueuedChunks() { return false; }
            @Override public String makeString() { return "Fish dimension "+world.getDimensionId(); }
            @Override public List getPossibleCreatures(EnumCreatureType type,int x,int y,int z) {
                var chunk = world.getChunkProvider().getChunkIfItExists(x >> 4, z >> 4);
                if (chunk != null) {
                    var override = ((StructureIndex.Holder)(Object)chunk).highway$structureSpawns(x,y,z,type.name(),null);
                    if (override != null) return override;
                }
                return BiomeRules.nativeSpawns(world, type, x, y, z);
            }
            @Override public ChunkPosition findClosestStructure(World level,String name,int x,int y,int z) {
                if (level != world || generator != source || Thread.currentThread() != owner)
                    throw new IllegalStateException("Foreign structure search");
                var provider = (Dimensions.Provider)world.provider;
                return generator.findNearestMapStructure((cx,cz) -> provider.storage().checkStructurePresence(world,cx,cz),
                        provider.key.toString(),name,x>>4,z>>4,8).map(start -> {
                    var b = start.bounds();
                    return new ChunkPosition((int)(((long)b.x0()+b.x1())>>1),b.y0(),(int)(((long)b.z0()+b.z1())>>1));
                }).orElse(null);
            }
            @Override public Chunk provideChunk(int cx,int cz) {
                if (Thread.currentThread() != owner) throw new IllegalStateException("Off-thread chunk creation");
                if (generator != source) throw new IllegalStateException("Stale generator");
                return ExtendedChunk.generate(world,cx,cz,generator,activeStates,id -> mapping.get(id).biomeID);
            }
            @Override public void populate(IChunkProvider provider,int cx,int cz) {}
            @Override public void recreateStructures(int cx,int cz) {}
        };
    }

    private static final class ProjectedBiomes extends WorldChunkManagerHell {
        private final java.util.function.BiFunction<Integer,Integer,Identifier> sample;
        private final Map<Identifier,BiomeGenBase> mapping;

        ProjectedBiomes(java.util.function.BiFunction<Integer,Integer,Identifier> sample, Map<Identifier,BiomeGenBase> mapping) {
            super(Objects.requireNonNull(mapping.get(sample.apply(0,0))),0,0);
            this.sample = sample;
            this.mapping = mapping;
        }
        @Override public BiomeGenBase getBiomeGenAt(int x,int z) { return Objects.requireNonNull(mapping.get(sample.apply(x,z))); }
        private BiomeGenBase[] fill(BiomeGenBase[] out,int x,int z,int w,int h,int scale) {
            if (out == null || out.length < w*h) out = new BiomeGenBase[w*h];
            for (int j=0;j<h;j++) for (int i=0;i<w;i++) out[j*w+i] = getBiomeGenAt((x+i)*scale,(z+j)*scale);
            return out;
        }
        @Override public BiomeGenBase[] getBiomesForGeneration(BiomeGenBase[] out,int x,int z,int w,int h) {
            return fill(out,x,z,w,h,4);
        }
        @Override public BiomeGenBase[] loadBlockGeneratorData(BiomeGenBase[] out,int x,int z,int w,int h) {
            return fill(out,x,z,w,h,1);
        }
        @Override public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out,int x,int z,int w,int h,boolean cache) {
            return fill(out,x,z,w,h,1);
        }
        @Override public boolean areBiomesViable(int x,int z,int radius,List allowed) {
            for (int u=(x-radius)>>2;u<=((x+radius)>>2);u++)
                for (int v=(z-radius)>>2;v<=((z+radius)>>2);v++)
                    if (!allowed.contains(getBiomeGenAt(u*4,v*4))) return false;
            return true;
        }
        @Override public ChunkPosition findBiomePosition(int x,int z,int radius,List allowed,java.util.Random random) {
            ChunkPosition chosen = null;
            int matches = 0;
            for (int u=(x-radius)>>2;u<=((x+radius)>>2);u++)
                for (int v=(z-radius)>>2;v<=((z+radius)>>2);v++)
                    if (allowed.contains(getBiomeGenAt(u*4,v*4)) && random.nextInt(++matches)==0)
                        chosen = new ChunkPosition(u*4,0,v*4);
            return chosen;
        }
        private float[] climate(float[] out,int x,int z,int w,int h,boolean rain) {
            if (out == null || out.length < w*h) out = new float[w*h];
            // Several data biomes can share one R196 projection. Resolve climate before losing the registry key.
            var registry = HighwayResourceReload.currentRegistries().lookupRegistry(Registries.BIOME).orElse(null);
            for (int j=0;j<h;j++) for (int i=0;i<w;i++) {
                var id = sample.apply(x+i,z+j);
                var biome = registry == null ? null : registry.getValue(id);
                if (biome != null) {
                    out[j*w+i] = rain ? biome.climateSettings().downfall() : biome.getBaseTemperature();
                } else {
                    var nativeBiome = mapping.get(id);
                    out[j*w+i] = rain ? nativeBiome.rainfall : nativeBiome.temperature;
                }
            }
            return out;
        }
        @Override public float[] getTemperatures(float[] out,int x,int z,int w,int h) {
            return climate(out,x,z,w,h,false);
        }
        @Override public float[] getRainfall(float[] out,int x,int z,int w,int h) {
            return climate(out,x,z,w,h,true);
        }
    }
}
