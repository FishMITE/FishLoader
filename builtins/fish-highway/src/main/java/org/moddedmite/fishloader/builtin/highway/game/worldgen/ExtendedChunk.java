package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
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
import org.moddedmite.fishloader.builtin.highway.game.WideSection;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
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
    public long revision;
    public final List<net.minecraft.world.level.levelgen.feature.Feature.Pos> updates = new ArrayList<>();

    public ExtendedChunk(Chunk chunk, Layout layout) {
        this.chunk = chunk;
        this.layout = layout;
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
        var proto = ProtoChunk.generate(generator,world.getSeed(),cx,cz,states,TAGS);
        if (!proto.getBlockTicks().isEmpty() || !proto.getFluidTicks().isEmpty()
                || !proto.getAllStarts().isEmpty() || !proto.getAllReferences().isEmpty())
            throw new UnsupportedOperationException("Extended tick queues and structure starts require a host adapter");
        var chunk = new Chunk(world,cx,cz);
        var data = of(chunk);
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
        data.updates.addAll(proto.postProcessing());
        ((StructureIndex.Holder)(Object)chunk).highway$structures(proto.structures());
        for (var tag : proto.blockEntities().values())
            chunk.addTileEntity(Objects.requireNonNull(TileEntity.createAndLoadEntity(tag)));
        for (var tag : proto.entities())
            chunk.addEntity(Objects.requireNonNull(EntityList.createEntityFromNBT((NBTTagCompound)tag,world)));
        data.relight();
        chunk.isTerrainPopulated = true;
        chunk.isModified = true;
        return chunk;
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
