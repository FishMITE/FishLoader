package net.minecraft.world.level.chunk.storage;

import org.moddedmite.fishloader.builtin.highway.game.serialization.BoundedNbt;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StoredState;
import java.io.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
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
        tag.setInteger("Version",1);
        tag.setString("Dimension",((Dimensions.Provider)chunk.worldObj.provider).key.toString());
        tag.setInteger("MinY",data.heights.minY());
        tag.setInteger("Height",data.heights.height());
        tag.setString("Generator",layout.generatorKey());
        tag.setInteger("GenerationVersion",layout.generationVersion());
        tag.setInteger("ConfigVersion",layout.configVersion());
        tag.setString("ConfigDigest",layout.configDigest());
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
            disk.setByteArray("BlockLight",section.getBlocklightArray().data.clone());
            if (layout.hasSkyLight()) disk.setByteArray("SkyLight",section.getSkylightArray().data.clone());
            sections.appendTag(disk);
        }
        tag.setTag("Sections",sections);
        tag.setCompoundTag("BiomeBorder",pack(data.heights.height()*5,i -> data.biomes[border(i)],SerializableChunkData::biome));
        int[] positions=new int[data.updates.size()*3];
        int n=0;
        for (var p : data.updates) {
            positions[n++]=p.x();
            positions[n++]=p.y();
            positions[n++]=p.z();
        }
        tag.setIntArray("PostProcessing",positions);
        level.setCompoundTag(KEY,tag);
    }

    public static NBTTagCompound parse(byte[] bytes,Dimensions.Provider provider,int x,int z) throws IOException {
        return parse(bytes,provider.key,provider.layout,x,z);
    }

    public static NBTTagCompound parse(byte[] bytes,Identifier dimension,Layout layout,int x,int z) throws IOException {
        var root=BoundedNbt.parse(bytes);
        var level=root.getCompoundTag("Level");
        var tag=level.getCompoundTag(KEY);
        require(!level.hasKey("Sections") && level.getTag("xPos") instanceof NBTTagInt a && a.data==x
                && level.getTag("zPos") instanceof NBTTagInt b && b.data==z,"coordinates");
        require(tag.getTag("Checksum") instanceof NBTTagInt,"checksum type");
        int checksum=tag.getInteger("Checksum");
        tag.removeTag("Checksum");
        require(BoundedNbt.checksum(level)==checksum,"checksum");
        require(tag.getInteger("Version")==1 && tag.getString("Status").equals("full")
                && tag.getLong("Revision")>0,"version/status/revision");
        require(tag.getString("Dimension").equals(dimension.toString())
                && tag.getInteger("MinY")==layout.physical().minY() && tag.getInteger("Height")==layout.physical().height()
                && tag.getString("Generator").equals(layout.generatorKey())
                && tag.getInteger("GenerationVersion")==layout.generationVersion()
                && tag.getInteger("ConfigVersion")==layout.configVersion()
                && tag.getString("ConfigDigest").equals(layout.configDigest()),"layout");
        require(level.getByteArray("Biomes").length==256 && level.getIntArray("HeightMap").length==256,"columns");
        for (int y : level.getIntArray("HeightMap"))
            require(y>=layout.physical().minY() && y<=layout.physical().endY(),"heightmap");
        var sections=tag.getTagList("Sections");
        var heights=layout.physical();
        require(sections.tagCount()==heights.getSectionsCount(),"section count");
        for (int i=0;i<sections.tagCount();i++) {
            int sy=heights.getSectionYFromSectionIndex(i);
            require(sections.tagAt(i) instanceof NBTTagCompound disk
                    && disk.getTag("SectionY") instanceof NBTTagInt y && y.data==sy,"Sections["+i+"].SectionY expected "+sy);
        }
        return level;
    }

    public static void read(Chunk chunk,NBTTagCompound level) {
        var data=ExtendedChunk.of(chunk);
        var tag=level.getCompoundTag(KEY);
        var provider=(Dimensions.Provider)chunk.worldObj.provider;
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
        var positions=tag.getIntArray("PostProcessing");
        require(positions.length%3==0,"updates");
        for (int i=0;i<positions.length;i+=3) {
            var pos = new Pos(positions[i],positions[i+1],positions[i+2]);
            require((pos.x()>>4)==chunk.xPosition && (pos.z()>>4)==chunk.zPosition && data.heights.contains(pos.y()),"update");
            data.updates.add(pos);
        }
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
}
