package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainWork;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.biome.BiomeManager;
import java.util.function.LongFunction;
import net.minecraft.*;
import net.minecraft.world.level.biome.NoiseBiomeChunk;

/** Per-save factory. The provider and chunk manager share the same seed-bound generator. */
public final class ChunkGeneratorFactory {
    private final LongFunction<? extends ChunkGenerator<BlockState,Identifier,NBTTagCompound>> bind;
    private final Map<Identifier,BiomeGenBase> mapping;
    private final DimensionManifest.Layout layout;
    private final List<BlockState> states;
    private ChunkGenerator<BlockState,Identifier,NBTTagCompound> source;
    private BiomeManager<Identifier> biomes;
    private long seed;
    private Set<Identifier> readableBiomes;

    public ChunkGeneratorFactory(DimensionManifest.Layout layout,
            LongFunction<? extends ChunkGenerator<BlockState,Identifier,NBTTagCompound>> bind,
            Map<Identifier,BiomeGenBase> mapping,List<BlockState> states) {
        this.layout = Objects.requireNonNull(layout);
        this.bind = Objects.requireNonNull(bind);
        this.mapping = Map.copyOf(mapping);
        this.states = List.copyOf(states);
        if (this.states.isEmpty() || !this.states.getFirst().isAir())
            throw new IllegalArgumentException("Default state must be air");
    }

    public DimensionManifest.Layout layout() { return layout; }
    SortedMap<Identifier,Integer> projections() {
        var result = new TreeMap<Identifier,Integer>();
        for (var key : readableBiomes) result.put(key,mapping.get(key).biomeID);
        return result;
    }

    boolean acceptsBiome(Identifier key) { return readableBiomes.contains(key); }

    void bind(long worldSeed, boolean hasHistory) {
        if (source != null) throw new IllegalStateException("Generator already bound");
        seed = worldSeed;
        var next = Objects.requireNonNull(bind.apply(seed));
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
        source = next;
    }

    Optional<TerrainWork<Integer>> prefetchWork(Identifier key) {
        return source instanceof NoiseBasedChunkGenerator<?,?> noise ? noise.prefetchWork(key,states) : Optional.empty();
    }

    void close() {
        source = null;
        readableBiomes = null;
        biomes = null;
    }

    DimensionEnvironment environment() { return source.environment(); }
    double coordinateScale() { return source.coordinateScale(); }

    WorldChunkManager biomes(World world) {
        var manager = Objects.requireNonNull(biomes);
        return new ProjectedBiomes((x,z) -> Objects.requireNonNull(mapping.get(manager.getBiome(x,layout.projectionY(),z))));
    }

    IChunkProvider chunks(World world) {
        if (seed != world.getSeed()) throw new IllegalStateException("Different world seed");
        var generator = Objects.requireNonNull(source);
        var manager = biomes;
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
                var biome = Dimensions.getBiome(world,x,y,z).orElseGet(() -> manager.getBiome(x,y,z));
                List<?> base = mapping.get(biome).getSpawnableList(type);
                base = BiomeEdits.spawns(biome, type.getCreatureClass(), base);
                var chunk = world.getChunkProvider().getChunkIfItExists(x >> 4, z >> 4);
                return chunk == null ? base : ((StructureIndex.Holder)(Object)chunk)
                        .highway$structureSpawns(x,y,z,type.name(),base);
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
                return ExtendedChunk.generate(world,cx,cz,generator,states,id -> mapping.get(id).biomeID);
            }
            @Override public void populate(IChunkProvider provider,int cx,int cz) {}
            @Override public void recreateStructures(int cx,int cz) {}
        };
    }

    private static final class ProjectedBiomes extends WorldChunkManagerHell {
        private final java.util.function.BiFunction<Integer,Integer,BiomeGenBase> sample;
        ProjectedBiomes(java.util.function.BiFunction<Integer,Integer,BiomeGenBase> sample) {
            super(sample.apply(0,0),0,0);
            this.sample = sample;
        }
        @Override public BiomeGenBase getBiomeGenAt(int x,int z) { return sample.apply(x,z); }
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
            for (int j=0;j<h;j++) for (int i=0;i<w;i++) {
                var biome = getBiomeGenAt(x+i,z+j);
                out[j*w+i] = rain ? biome.rainfall : biome.temperature;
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
