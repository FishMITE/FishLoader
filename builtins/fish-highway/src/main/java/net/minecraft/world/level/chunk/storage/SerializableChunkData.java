package net.minecraft.world.level.chunk.storage;

import org.moddedmite.fishloader.builtin.highway.game.serialization.BoundedNbt;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StoredState;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StructureStorage;
import java.io.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import java.util.*;
import java.util.function.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Entry;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Generation;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;

/** Stable palettes for extended sections. Anvil still owns entities, tiles, ticks and attachments. */
public final class SerializableChunkData {
    public static final String KEY = "HighwayWorldgen";
    private SerializableChunkData() {}

    private static void require(boolean valid,String field) {
        if (!valid) throw new RegistrySerializationException("Invalid extended chunk "+field);
    }

    private static <T> NBTTagCompound pack(int count,IntFunction<T> at,Function<T,NBTTagCompound> encode) {
        var ids = new LinkedHashMap<T,Integer>();
        int[] indices = new int[count];
        for (int i=0;i<count;i++) indices[i]=ids.computeIfAbsent(Objects.requireNonNull(at.apply(i)),k -> ids.size());
        var result = new NBTTagCompound();
        var palette = new NBTTagList();
        for (var value : ids.keySet()) palette.appendTag(encode.apply(value));
        result.setTag("palette",palette);
        if (ids.size()>1) {
            int bits = Integer.SIZE-Integer.numberOfLeadingZeros(ids.size()-1), per = 32/bits;
            int[] data = new int[Math.ceilDiv(count,per)];
            for (int i=0;i<count;i++) data[i/per] |= indices[i] << ((i%per)*bits);
            result.setIntArray("data",data);
        }
        return result;
    }

    private static <T> void unpack(NBTTagCompound tag,int count,Function<NBTTagCompound,T> decode,BiConsumer<Integer,T> set) {
        var palette = tag.getTagList("palette");
        int size=palette.tagCount();
        require(size>=1 && size<=count,"palette length");
        var entries = new ArrayList<T>(size);
        for (int i=0;i<size;i++) entries.add(decode.apply((NBTTagCompound)palette.tagAt(i)));
        require(new HashSet<>(entries).size()==size,"duplicate palette value");
        if (size==1) {
            require(!tag.hasKey("data"),"single palette data");
            for (int i=0;i<count;i++) set.accept(i,entries.getFirst());
            return;
        }
        int bits=Integer.SIZE-Integer.numberOfLeadingZeros(size-1), per=32/bits;
        int[] data=tag.getIntArray("data");
        require(data.length==Math.ceilDiv(count,per),"packed length");
        int next=0;
        for (int i=0;i<count;i++) {
            int index=(data[i/per]>>>((i%per)*bits)) & ((1<<bits)-1);
            require(index<size && index<=next,"palette index");
            if (index==next) next++;
            set.accept(i,entries.get(index));
            if ((i+1)%per==0 || i+1==count) {
                int used = (i%per+1)*bits;
                require(used==32 || (data[i/per]>>>used)==0,"padding");
            }
        }
        require(next==size,"unused palette value");
    }

    private static NBTTagCompound biome(Identifier id) {
        var tag=new NBTTagCompound();
        tag.setString("Name",id.toString());
        return tag;
    }

    private static int interior(int section,int i) {
        return (section*4+(i>>4))*36+((i&3)+1)*6+((i>>2)&3)+1;
    }

    private static int border(int i) {
        int j=i%20;
        int z=j<6 ? 0 : j>=14 ? 5 : 1+(j-6)/2;
        int x=j<6 ? j : j>=14 ? j-14 : (j&1)*5;
        return i/20*36+x*6+z;
    }

    public static void copyOf(Chunk chunk,NBTTagCompound level) {
        var data = ExtendedChunk.of(chunk);
        var layout=data.layout;
        var tag=new NBTTagCompound();
        tag.setInteger("Version",data.storageVersion);
        tag.setString("Dimension",((Dimensions.Provider)chunk.worldObj.provider).key.toString());
        tag.setInteger("MinY",data.heights.minY());
        tag.setInteger("Height",data.heights.height());
        tag.setString("Generator",layout.generatorKey());
        tag.setInteger("GenerationVersion",data.generation.generationVersion());
        tag.setInteger("ConfigVersion",data.generation.configVersion());
        tag.setString("ConfigDigest",data.generation.configDigest());
        tag.setLong("Revision",Math.incrementExact(data.revision));
        tag.setString("Status","full");
        var sections=new NBTTagList();
        for (int index=0;index<chunk.storageArrays.length;index++) {
            var section=chunk.storageArrays[index];
            var disk=new NBTTagCompound();
            disk.setInteger("SectionY",data.heights.getSectionYFromSectionIndex(index));
            var wide=(WideSection)(Object)section;
            disk.setCompoundTag("block_states",pack(4096,i -> {
                int x=i&15,z=(i>>4)&15,y=i>>8;
                return StoredState.capture(section.getExtBlockID(x,y,z),section.getExtBlockMetadata(x,y,z),wide.highway$extension(i));
            },StoredState::write));
            int sectionIndex=index;
            disk.setCompoundTag("noise_biomes",pack(64,i -> data.biomes[interior(sectionIndex,i)],SerializableChunkData::biome));
            if (data.storageVersion==2) {
                disk.setByteArray("BlockLight",section.getBlocklightArray().data.clone());
                if (layout.hasSkyLight()) disk.setByteArray("SkyLight",section.getSkylightArray().data.clone());
            }
            sections.appendTag(disk);
        }
        tag.setTag("Sections",sections);
        tag.setCompoundTag("BiomeBorder",pack(data.heights.height()*5,i -> data.biomes[border(i)],SerializableChunkData::biome));
        data.structures.write(tag);
        level.setCompoundTag(KEY,tag);
    }

    public static NBTTagCompound parse(byte[] bytes,Dimensions.Provider provider,int x,int z) throws IOException {
        return parse(bytes,provider.key,provider.entry,x,z);
    }

    public static NBTTagCompound parse(byte[] bytes,Identifier dimension,Layout layout,int x,int z) throws IOException {
        return parse(bytes,dimension,new Entry(2,layout,false,""),x,z);
    }

    private static Generation identity(NBTTagCompound tag) {
        require(tag.getTag("GenerationVersion") instanceof NBTTagInt && tag.getTag("ConfigVersion") instanceof NBTTagInt
                && tag.getTag("ConfigDigest") instanceof NBTTagString,"generation fields");
        try {
            return new Generation(tag.getInteger("GenerationVersion"),tag.getInteger("ConfigVersion"),tag.getString("ConfigDigest"));
        } catch (IllegalArgumentException error) {
            throw new RegistrySerializationException("Invalid generation identity",error);
        }
    }

    public static NBTTagCompound parse(byte[] bytes,Identifier dimension,Entry entry,int x,int z) throws IOException {
        var layout = entry.layout();
        var root=BoundedNbt.parse(bytes);
        var level=root.getCompoundTag("Level");
        var tag=level.getCompoundTag(KEY);
        require(!level.hasKey("Sections") && level.getTag("xPos") instanceof NBTTagInt a && a.data==x
                && level.getTag("zPos") instanceof NBTTagInt b && b.data==z,"coordinates");
        require(tag.getTag("Checksum") instanceof NBTTagInt,"checksum type");
        int checksum=tag.getInteger("Checksum");
        tag.removeTag("Checksum");
        require(BoundedNbt.checksum(level)==checksum,"checksum");
        require((tag.getInteger("Version")==2 || tag.getInteger("Version")==3) && tag.getString("Status").equals("full")
                && tag.getLong("Revision")>0,"version/status/revision");
        require(tag.getString("Dimension").equals(dimension.toString())
                && tag.getInteger("MinY")==layout.physical().minY() && tag.getInteger("Height")==layout.physical().height()
                && tag.getString("Generator").equals(layout.generatorKey())
                && entry.accepts(identity(tag)),"layout");
        require(!tag.hasKey("Operations"),"unresolved external Operations");
        StructureStorage.read(tag,dimension.toString(),x,z,layout.generation());
        require(level.getByteArray("Biomes").length==256 && level.getIntArray("HeightMap").length==256,"columns");
        for (int y : level.getIntArray("HeightMap"))
            require(y>=layout.physical().minY() && y<=layout.physical().endY(),"heightmap");
        var sections=tag.getTagList("Sections");
        var heights=layout.physical();
        require(sections.tagCount()==heights.getSectionsCount(),"section count");
        for (int i=0;i<sections.tagCount();i++) {
            int sy=heights.getSectionYFromSectionIndex(i);
            if (tag.getInteger("Version")==3) {
                require(sections.tagAt(i) instanceof NBTTagCompound disk && !disk.hasKey("BlockLight")
                        && !disk.hasKey("SkyLight") && disk.hasKey("block_states") && disk.hasKey("noise_biomes"),"version 3 section");
            }
            require(sections.tagAt(i) instanceof NBTTagCompound disk
                    && disk.getTag("SectionY") instanceof NBTTagInt y && y.data==sy,"Sections["+i+"].SectionY expected "+sy);
        }
        return level;
    }

    public static void read(Chunk chunk,NBTTagCompound level) {
        var data=ExtendedChunk.of(chunk);
        var tag=level.getCompoundTag(KEY);
        var provider=(Dimensions.Provider)chunk.worldObj.provider;
        data.structures=StructureStorage.read(tag,provider.key.toString(),chunk.xPosition,chunk.zPosition,provider.layout.generation());
        Function<NBTTagCompound,Identifier> decode = entry -> {
            var id=Identifier.parse(entry.getString("Name"));
            require(provider.acceptsBiome(id),"unknown biome "+id);
            return id;
        };
        var sections=tag.getTagList("Sections");
        for (int i=0;i<sections.tagCount();i++) {
            var disk=(NBTTagCompound)sections.tagAt(i);
            int sy=data.heights.getSectionYFromSectionIndex(i);
            unpack(disk.getCompoundTag("block_states"),4096,state -> StoredState.read(state).resolve(),
                    (j,state) -> data.set(j&15,sy*16+(j>>8),(j>>4)&15,state));
            int sectionIndex=i;
            unpack(disk.getCompoundTag("noise_biomes"),64,decode,(j,id) -> data.biomes[interior(sectionIndex,j)]=id);
            // Version 3 drops derived light arrays. LOADING_PYRAMID rebuilds both channels before FULL.
            if (tag.getInteger("Version")==3) continue;
            var section=chunk.storageArrays[i];
            require(disk.getByteArray("BlockLight").length==2048,"BlockLight");
            section.setBlocklightArray(new NibbleArray(disk.getByteArray("BlockLight")));
            require(disk.hasKey("SkyLight")==data.layout.hasSkyLight(),"SkyLight presence");
            if (data.layout.hasSkyLight()) {
                require(disk.getByteArray("SkyLight").length==2048,"SkyLight");
                section.setSkylightArray(new NibbleArray(disk.getByteArray("SkyLight")));
            }
        }
        unpack(tag.getCompoundTag("BiomeBorder"),data.heights.height()*5,decode,(j,id) -> data.biomes[border(j)]=id);
        data.storageVersion=tag.getInteger("Version");
        data.generation=identity(tag);
        data.revision=tag.getLong("Revision");
    }

    public static byte[] write(NBTTagCompound level) throws IOException {
        var root=new NBTTagCompound();
        root.setCompoundTag("Level",level);
        var tag=level.getCompoundTag(KEY);
        tag.removeTag("Checksum");
        tag.setInteger("Checksum",BoundedNbt.checksum(level));
        var buffer=new ByteArrayOutputStream();
        NBTBase.writeNamedTag(root,new DataOutputStream(buffer));
        return buffer.toByteArray();
    }

    /** Offline v2/v3 -> v3 converter. All spatial coordinates stay in absolute world space. */
    public static final class ChunkHeightMigration {
        private ChunkHeightMigration() {}

        public static void checkEntity(NBTTagCompound entity, HeightRange range) throws IOException {
            var pos = entity.getTagList("Pos");
            if (pos.tagCount()!=3 || !(pos.tagAt(1) instanceof NBTTagDouble y)
                    || !(y.data>=range.minY() && y.data<range.endY())) throw new IOException("Entity or player outside new height");
            if (entity.hasKey("Riding")) checkEntity(entity.getCompoundTag("Riding"),range);
        }

        private static void checkPositions(NBTTagCompound level, HeightRange range) throws IOException {
            for (var name : List.of("EntityData","TileEntityData","TileTicks")) {
                if (!level.hasKey(name)) continue;
                if (!(level.getTag(name) instanceof NBTTagList list)) throw new IOException("Invalid "+name);
                for (int i=0;i<list.tagCount();i++) {
                    if (!(list.tagAt(i) instanceof NBTTagCompound tag)) throw new IOException("Invalid "+name);
                    if (name.equals("EntityData")) checkEntity(tag,range);
                    else if (!(tag.getTag("y") instanceof NBTTagInt y) || !range.contains(y.data))
                        throw new IOException(name+" outside new height");
                }
            }
        }

        public static byte[] convert(byte[] bytes, Identifier dimension, Entry before, Entry after, int x, int z,
                                     Predicate<Identifier> acceptsBiome) throws IOException {
            var level = parse(bytes,dimension,before,x,z);
            var tag = level.getCompoundTag(KEY);
            var old = before.layout().physical();
            var range = after.layout().physical();
            checkPositions(level,range);
            Function<NBTTagCompound,Identifier> decode = value -> {
                var key = Identifier.parse(value.getString("Name"));
                if (!acceptsBiome.test(key)) throw new IllegalArgumentException("Missing biome "+key);
                return key;
            };
            var sections = tag.getTagList("Sections");
            var biomes = new Identifier[old.sectionCount()*64];
            var top = new int[256];
            Arrays.fill(top,range.minY());
            for (int i=0;i<sections.tagCount();i++) {
                var section = (NBTTagCompound)sections.tagAt(i);
                int base = section.getInteger("SectionY")*16;
                int offset = i*64;
                if (tag.getInteger("Version")==2 && (section.getByteArray("BlockLight").length!=2048
                        || section.hasKey("SkyLight")!=before.layout().hasSkyLight()
                        || before.layout().hasSkyLight() && section.getByteArray("SkyLight").length!=2048))
                    throw new IOException("Invalid source lighting");
                unpack(section.getCompoundTag("noise_biomes"),64,decode,(j,key) -> biomes[offset+j]=key);
                unpack(section.getCompoundTag("block_states"),4096,state -> StoredState.read(state).resolve(),(j,state) -> {
                    if (state.isAir()) return;
                    int y = base+(j>>8);
                    if (!range.contains(y)) throw new IllegalArgumentException("Would discard block at Y="+y);
                    if (Block.lightOpacity[state.getBlock().blockID]>0) top[j&255]=y+1;
                });
                section.removeTag("BlockLight");
                section.removeTag("SkyLight");
            }
            var next = new NBTTagList();
            for (int base=range.minY();base<range.endY();base+=16) {
                if (old.contains(base)) {
                    next.appendTag(sections.tagAt(old.sectionIndex(base)));
                    continue;
                }
                var section = new NBTTagCompound();
                section.setInteger("SectionY",base/16);
                var air = new StoredState(BlockSerialization.AIR,-1,Map.of());
                section.setCompoundTag("block_states",pack(4096,j -> air,StoredState::write));
                // Extend the nearest quart layer without regenerating any saved biome.
                int edge = base<old.minY() ? 0 : biomes.length-16;
                section.setCompoundTag("noise_biomes",pack(64,j -> biomes[edge+(j&15)],SerializableChunkData::biome));
                next.appendTag(section);
            }
            var border = new Identifier[old.height()*5];
            unpack(tag.getCompoundTag("BiomeBorder"),border.length,decode,(j,key) -> border[j]=key);
            int shift = (range.minY()-old.minY())/4;
            tag.setCompoundTag("BiomeBorder",pack(range.height()*5,
                    j -> border[Math.clamp(j/20+shift,0,old.height()/4-1)*20+j%20],SerializableChunkData::biome));
            tag.setTag("Sections",next);
            tag.setInteger("MinY",range.minY());
            tag.setInteger("Height",range.height());
            tag.setString("Generator",after.layout().generatorKey());
            tag.setInteger("Version",3);
            tag.setLong("Revision",Math.incrementExact(tag.getLong("Revision")));
            level.setIntArray("HeightMap",top);
            byte[] result = write(level);
            parse(result,dimension,after,x,z); // includes structure bounds and original generation identity
            return result;
        }
    }
}
