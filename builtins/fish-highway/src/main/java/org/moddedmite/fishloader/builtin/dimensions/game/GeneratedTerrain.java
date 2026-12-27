package org.moddedmite.fishloader.builtin.dimensions.game;

import org.moddedmite.fishloader.builtin.worldgen.api.DimensionEnvironment;
import java.util.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.BiomeEdits;
import org.moddedmite.fishloader.builtin.highway.api.StructureIndex;
import java.util.function.Function;
import java.util.function.LongFunction;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.worldgen.api.ChunkSource;
import org.moddedmite.fishloader.builtin.worldgen.api.HeightRange;

/** Per-save factory. The provider and chunk manager share the same seed-bound generator. */
public final class GeneratedTerrain<S,B> implements Dimensions.Factory {
    private final LongFunction<ChunkSource<S,B>> bind;
    private final Map<B,BiomeGenBase> mapping;
    private final Function<Chunk,ChunkSource.Writer<S>> writer;
    private ChunkSource<S,B> source;
    private long seed;

    public GeneratedTerrain(LongFunction<ChunkSource<S,B>> bind, Map<B,BiomeGenBase> mapping,
                            Function<Chunk,ChunkSource.Writer<S>> writer) {
        this.bind = Objects.requireNonNull(bind);
        this.mapping = Map.copyOf(mapping);
        this.writer = Objects.requireNonNull(writer);
    }

    private ChunkSource<S,B> source(World world) {
        if (source == null) {
            seed = world.getSeed();
            var next = bind.apply(seed);
            if (!next.heights().equals(new HeightRange(0,256))) throw new IllegalArgumentException("Unsupported R196 height");
            for (var key : next.biomes()) {
                var biome = mapping.get(key);
                if (biome == null || biome.biomeID < 0 || biome.biomeID >= 255 ||
                        BiomeGenBase.biomeList[biome.biomeID] != biome)
                    throw new IllegalArgumentException("Missing or invalid R196 biome mapping for "+key);
            }
            source = next;
        }
        if (seed != world.getSeed()) throw new IllegalStateException("Different world seed");
        return source;
    }

    @Override public DimensionEnvironment environment() { return source.environment(); }
    @Override public double coordinateScale() { return source.coordinateScale(); }

    @Override public Collection<BiomeGenBase> clientBiomes() {
        return source.biomes().stream().map(mapping::get).distinct().toList();
    }

    @Override public WorldChunkManager biomes(World world) {
        var generator = source(world);
        return new ProjectedBiomes((x,z) -> Objects.requireNonNull(mapping.get(generator.biome(x,z))));
    }

    @Override public IChunkProvider chunks(World world) {
        var generator = source(world);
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
                var biome = generator.biome(x,z);
                List<?> base = mapping.get(biome).getSpawnableList(type);
                if (biome instanceof Identifier id) base = BiomeEdits.spawns(id, type.getCreatureClass(), base);
                var chunk = world.getChunkProvider().getChunkIfItExists(x >> 4, z >> 4);
                return chunk == null ? base : ((StructureIndex.Holder)(Object)chunk)
                        .highway$structureSpawns(x,y,z,type.name(),base);
            }
            @Override public ChunkPosition findClosestStructure(World level,String name,int x,int y,int z) {
                return null;
            }
            @Override public Chunk provideChunk(int cx,int cz) {
                if (Thread.currentThread() != owner) throw new IllegalStateException("Off-thread chunk creation");
                var chunk = new Chunk(world,cx,cz);
                var output = writer.apply(chunk);
                var refs = new ArrayList<StructureIndex.Reference>();
                generator.generate(cx,cz,new ChunkSource.Writer<S>() {
                    public void set(int x,int y,int z,S state) { output.set(x,y,z,state); }
                    public void structure(String id,int[] boxes) {
                        refs.add(StructureIndex.Reference.decode(Identifier.parse(id),boxes));
                        output.structure(id,boxes);
                    }
                });
                if (!refs.isEmpty()) ((StructureIndex.Holder)(Object)chunk).highway$structures(new StructureIndex(refs));
                var biomes = chunk.getBiomeArray();
                for (int z=0;z<16;z++) for (int x=0;x<16;x++)
                    biomes[z*16+x] = (byte)mapping.get(generator.biome(cx*16+x,cz*16+z)).biomeID;
                chunk.generateSkylightMap(true);
                chunk.isTerrainPopulated = true;
                chunk.isModified = true;
                return chunk;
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
