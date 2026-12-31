package org.moddedmite.fishloader.builtin.highway.game.chunk;

import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StructureStorage;
import org.moddedmite.fishloader.builtin.highway.game.serialization.GenerationTicks;
import java.util.*;
import java.util.function.ToIntFunction;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Generation;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Per-host-chunk data. Section arrays use relative indices, all world positions remain absolute. */
public final class ExtendedChunk {
    public interface Access {
        ExtendedChunk highway$extended();
    }

    public final Chunk chunk;
    public final Layout layout;
    public final HeightRange heights;
    public final Identifier[] biomes;
    public final BiomeManager<Identifier> manager;
    public Generation generation;
    public int storageVersion = 2;
    public long revision;
    /** Fingerprint of the last verified load or accepted save, including its revision. */
    private String storageStamp;
    private long storedRevision;

    public String storageStamp() {
        if (revision!=storedRevision) throw new IllegalStateException("Stale chunk revision");
        return storageStamp;
    }

    public void recordStorage(String stamp) {
        storageStamp = Objects.requireNonNull(stamp);
        storedRevision = revision;
    }
    public StructureStorage structures = StructureStorage.EMPTY;

    public ExtendedChunk(Chunk chunk, Layout layout) {
        this.chunk = chunk;
        this.layout = layout;
        generation = layout.identity();
        heights = layout.physical();
        chunk.storageArrays = new ExtendedBlockStorage[heights.getSectionsCount()];
        for (int i=0;i<chunk.storageArrays.length;i++)
            chunk.storageArrays[i] = new ExtendedBlockStorage(heights.getSectionYFromSectionIndex(i)*16,layout.hasSkyLight());
        Arrays.fill(chunk.heightMap,heights.minY());
        Arrays.fill(chunk.precipitationHeightMap,heights.minY());
        biomes = new Identifier[heights.height()/4*36];
        manager = new BiomeManager<>(this::getNoiseBiome,BiomeManager.obfuscateSeed(chunk.worldObj.getSeed()));
    }

    private static final ProtoChunk.Tags<NBTTagCompound> TAGS = new ProtoChunk.Tags<>() {
        public NBTTagCompound copy(NBTTagCompound tag) { return (NBTTagCompound)tag.copy(); }
        public Pos position(NBTTagCompound tag) {
            if (tag.hasKey("Pos")) {
                var list = tag.getTagList("Pos");
                if (list.tagCount()!=3) throw new IllegalArgumentException("Invalid entity position");
                return new Pos(coord(list,0),coord(list,1),coord(list,2));
            }
            if (!(tag.getTag("x") instanceof NBTTagInt x && tag.getTag("y") instanceof NBTTagInt y
                    && tag.getTag("z") instanceof NBTTagInt z)) throw new IllegalArgumentException("Missing position");
            return new Pos(x.data,y.data,z.data);
        }
        private int coord(NBTTagList list,int index) {
            double point = ((NBTTagDouble)list.tagAt(index)).data;
            if (!Double.isFinite(point)) throw new IllegalArgumentException("Invalid coordinate");
            return (int)Math.floor(point);
        }
    };

    public static Chunk generate(World world,int cx,int cz,ChunkGenerator<BlockState,Identifier,NBTTagCompound> generator,
                                 List<BlockState> states,ToIntFunction<Identifier> project) {
        var proto = ProtoChunk.generate(generator,world.getSeed(),cx,cz,states,TAGS,
                Dimensions.claimTerrain(world,cx,cz));
        var provider = (Dimensions.Provider)world.provider;
        var chunk = new Chunk(world,cx,cz);
        var data = of(chunk);
        data.structures = new StructureStorage(proto.getAllStarts(),proto.getAllReferences())
                .validate(provider.key.toString(),cx,cz,data.layout.generation());
        int cursor = 0;
        for (int y=data.heights.minY()/4;y<data.heights.endY()/4;y++)
            for (int u=-1;u<=4;u++) for (int v=-1;v<=4;v++)
                data.biomes[cursor++] = proto.getNoiseBiome(cx*4+u,y,cz*4+v);
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            int bx=cx*16+x, bz=cz*16+z;
            chunk.getBiomeArray()[z*16+x]=(byte)project.applyAsInt(proto.getBiome(bx,data.layout.projectionY(),bz));
            for (int y=data.heights.minY();y<data.heights.endY();y++) {
                var state=proto.getBlockState(bx,y,bz);
                if (!state.isAir()) data.set(x,y,z,state);
            }
        }
        Highway.generateTerrain(chunk);
        ((StructureIndex.Holder)(Object)chunk).highway$structures(proto.structures());
        for (var entry : proto.blockEntities().entrySet()) {
            if (data.matches(proto,entry.getKey()))
                chunk.addTileEntity(Objects.requireNonNull(TileEntity.createAndLoadEntity(entry.getValue())));
        }
        return new Handoff(provider,proto,generator).run(Optional.empty(),() -> chunk);
    }

    /** A TerrainPass can supersede deferred work, including metadata-only edits. */
    public boolean matches(ProtoChunk<BlockState,Identifier,NBTTagCompound> proto,Pos pos) {
        var section = (WideSection)(Object)chunk.storageArrays[heights.sectionIndex(pos.y())];
        return section.highway$state(pos.x()&15,pos.y()&15,pos.z()&15)
                .equals(proto.getBlockState(pos.x(),pos.y(),pos.z()));
    }

    public static Chunk loaded(Chunk chunk) {
        return new Handoff((Dimensions.Provider)chunk.worldObj.provider,null,null).run(Optional.of(chunk),
                () -> { throw new IllegalStateException("Loading cannot regenerate terrain"); });
    }

    // R196 looks up the chunk through World and inserts live entities. Never run it before publication.
    private Long originalMobSeed;

    public void spawnOriginalMobs() {
        if (originalMobSeed == null) return;
        long seed = originalMobSeed;
        originalMobSeed = null;
        net.minecraft.world.level.NaturalSpawner.spawnMobsForChunkGeneration(chunk, new Random(seed));
    }

    private record Handoff(Dimensions.Provider provider,ProtoChunk<BlockState,Identifier,NBTTagCompound> proto,
                           ChunkGenerator<BlockState,Identifier,NBTTagCompound> generator)
            implements ChunkStatusTasks<Chunk> {
        public void loadStructureStarts(Chunk chunk) {
            if (of(chunk).revision<=0) throw new IllegalStateException("Missing saved chunk revision");
        }
        public void dropNoiseBiomes(Chunk chunk) {
            // The saved border is required for no-load biome queries. No sampler cache survives decoding.
        }
        public void initializeLight(Chunk chunk) {
            if (chunk.storageArrays.length!=of(chunk).heights.getSectionsCount())
                throw new IllegalStateException("Wrong light section count");
        }
        public void light(Chunk chunk) { of(chunk).relight(); }
        public void generateSpawn(Chunk chunk) {
            generator.spawnOriginalMobs(chunk.xPosition, chunk.zPosition, seed -> of(chunk).originalMobSeed = seed);
            var ids = new HashSet<UUID>();
            for (var tag : proto.entities()) {
                var entity = Objects.requireNonNull(EntityList.createEntityFromNBT(tag,chunk.worldObj));
                if (entity.isExpectedToHaveUUID() && !ids.add(Objects.requireNonNull(entity.getUniqueID())))
                    throw new IllegalArgumentException("Duplicate generated entity "+entity.getUniqueID());
                chunk.addEntity(entity);
            }
        }
        public void full(Chunk chunk) {
            var session = Dimensions.layout();
            if (session==null || Thread.currentThread()!=session.owner()
                    || session.server().worldServerForDimension(provider.dimensionId)!=chunk.worldObj)
                throw new IllegalStateException("Stale chunk handoff");
            if (proto==null) return;
            chunk.isTerrainPopulated = true;
            chunk.isModified = true;
            var ticks = GenerationTicks.collect(chunk,proto);
            var structures = of(chunk).structures;
            if (!ticks.isEmpty() || !proto.blockEntities().isEmpty() || !proto.entities().isEmpty()
                    || !structures.starts().isEmpty() || !structures.references().isEmpty())
                provider.storage().prepare(chunk.worldObj,chunk,ticks);
        }
    }

    private static final HeightRange CLASSIC = new HeightRange(0,256);

    public static HeightRange heights(World world) {
        var layout = layout(world);
        return layout == null ? CLASSIC : layout.physical();
    }

    public static Layout layout(World world) {
        return world != null && world.provider instanceof Dimensions.Provider p ? p.layout : null;
    }

    public static ExtendedChunk of(Chunk chunk) {
        return chunk == null ? null : ((Access)(Object)chunk).highway$extended();
    }

    public static int index(Chunk chunk, int y) {
        var data = of(chunk);
        return data == null ? y >> 4 : data.heights.sectionIndex(y);
    }

    public static int bucket(HeightRange heights, double y) {
        return Math.clamp(heights.getSectionIndex((int)Math.floor(y)),0,heights.getSectionsCount()-1);
    }

    public Identifier getNoiseBiome(int x,int y,int z) {
        int row = Math.clamp(y,heights.minY()/4,heights.getMaxY()>>2)-heights.minY()/4;
        int u = Objects.checkIndex(x-chunk.xPosition*4+1,6);
        int v = Objects.checkIndex(z-chunk.zPosition*4+1,6);
        return biomes[row*36+u*6+v];
    }

    public void set(int x,int y,int z,BlockState state) {
        var section = chunk.storageArrays[heights.sectionIndex(y)];
        section.setExtBlockID(x,y&15,z,state.isAir() ? 0 : state.getBlock().blockID);
        section.setExtBlockMetadata(x,y&15,z,state.getMetadata());
        if (!state.isAir()) ((WideSection)(Object)section).highway$store(x,y&15,z,state);
    }

    public int light(boolean sky,int x,int y,int z) {
        if (sky && !layout.hasSkyLight()) return 0;
        if (!heights.contains(y)) return sky && y>=heights.endY() && !layout.hasCeiling() ? 15 : 0;
        var section = chunk.storageArrays[heights.sectionIndex(y)];
        return sky ? section.getExtSkylightValue(x&15,y&15,z&15) : section.getExtBlocklightValue(x&15,y&15,z&15);
    }

    public void relight() {
        var neighbors = new ArrayList<ExtendedChunk>();
        neighbors.add(this);
        if (chunk.isChunkLoaded) {
            var provider = chunk.worldObj.getChunkProvider();
            for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
                if (x==0 && z==0) continue;
                var next = of(provider.getChunkIfItExists(chunk.xPosition+x,chunk.zPosition+z));
                if (next!=null && next.chunk.isChunkLoaded) neighbors.add(next);
            }
        }
        rebuild(neighbors);
    }

    private static void rebuild(List<ExtendedChunk> chunks) {
        var layout = chunks.getFirst().layout;
        var range = layout.physical();
        int[][] edges = new int[chunks.size()][4];
        for (int i=0;i<edges.length;i++) {
            Arrays.fill(edges[i],-1);
            var a = chunks.get(i).chunk;
            for (int j=0;j<edges.length;j++) {
                var b = chunks.get(j).chunk;
                int dx=b.xPosition-a.xPosition, dz=b.zPosition-a.zPosition;
                if (Math.abs(dx)+Math.abs(dz)==1) edges[i][dx<0 ? 0 : dx>0 ? 1 : dz<0 ? 2 : 3]=j;
            }
        }
        var engine = new LevelLightEngine(range,edges);
        for (int c=0;c<chunks.size();c++) {
            var chunk = chunks.get(c).chunk;
            for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                int top=range.minY(), surface=top;
                int sun = layout.hasSkyLight() && !layout.hasCeiling() ? 15 : 0;
                for (int y=range.getMaxY();y>=range.minY();y--) {
                    int id=chunk.storageArrays[range.sectionIndex(y)].getExtBlockID(x,y&15,z);
                    int opacity = Block.lightOpacity[id];
                    if (id!=0 && surface==range.minY()) surface=y+1;
                    if (opacity>0 && top==range.minY()) top=y+1;
                    if (opacity>0 || sun<15) sun=Math.max(0,sun-Math.max(1,opacity));
                    int emission=Block.lightValue[id], sky=sun;
                    // This outer ring cannot be influenced by a changed source in the center chunk.
                    // Preserve light coming in from loaded chunks beyond the rebuild window.
                    var origin=chunks.getFirst().chunk;
                    int dx=(chunk.xPosition-origin.xPosition)*16+x, dz=(chunk.zPosition-origin.zPosition)*16+z;
                    if (dx == -15 || dx == 30 || dz == -15 || dz == 30) {
                        emission=Math.max(emission,chunks.get(c).light(false,x,y,z));
                        sky=Math.max(sky,chunks.get(c).light(true,x,y,z));
                    }
                    engine.set(engine.index(c,x,y,z),opacity,emission,sky);
                }
                chunk.heightMap[z*16+x]=top;
                chunk.precipitationHeightMap[z*16+x]=surface;
            }
        }
        engine.propagate(false);
        if (layout.hasSkyLight()) engine.propagate(true);
        for (int c=0;c<chunks.size();c++) {
            var chunk = chunks.get(c).chunk;
            for (int y=range.minY();y<range.endY();y++) {
                var section = chunk.storageArrays[range.sectionIndex(y)];
                for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                    // Outside the affected radius preserve contributions from chunks outside this window.
                    var origin = chunks.getFirst().chunk;
                    int dx = (chunk.xPosition-origin.xPosition)*16+x, dz=(chunk.zPosition-origin.zPosition)*16+z;
                    if (dx < -14 || dx>29 || dz < -14 || dz>29) continue;
                    int index = engine.index(c,x,y,z);
                    section.setExtBlocklightValue(x,y&15,z,engine.brightness(index,false));
                    if (layout.hasSkyLight()) section.getSkylightArray().set(x,y&15,z,engine.brightness(index,true));
                }
            }
        }
    }
}
