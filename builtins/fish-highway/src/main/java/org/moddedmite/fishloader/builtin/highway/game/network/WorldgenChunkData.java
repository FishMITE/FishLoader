package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import net.minecraft.Chunk;
import net.minecraft.World;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.moddedmite.fishloader.builtin.highway.game.chunk.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout.Entry;
import org.moddedmite.fishloader.builtin.highway.game.serialization.palette.SimpleBitStorage;

/** Terrain and visible block entities in FULL. Decode into an unpublished chunk, never an existing world column. */
public final class WorldgenChunkData {
    private WorldgenChunkData() {}

    public interface Listener {
        Cache highway$cache(World world);
        void highway$clearColumns();
    }

    /** Keep the original provider until its last published column has been retired. */
    public static final class ClientColumns implements Cache {
        private record Pos(int x,int z) {}
        private final Set<Pos> published = new HashSet<>();
        private Cache provider;

        public Cache bind(Cache next) {
            if (provider!=null && provider!=next) throw new IllegalStateException("Changed provider");
            provider = Objects.requireNonNull(next);
            return this;
        }

        @Override public Chunk highway$current(int x,int z) { return provider.highway$current(x,z); }

        @Override public void highway$publish(int x,int z,Chunk snapshot) {
            provider.highway$publish(x,z,snapshot);
            if (snapshot==null) published.remove(new Pos(x,z));
            else published.add(new Pos(x,z));
        }

        public void clear() {
            var old = provider;
            provider = null;
            var positions = List.copyOf(published);
            published.clear();
            for (var pos : positions) old.highway$publish(pos.x,pos.z,null);
        }
    }

    /** A null snapshot terminates the watch. */
    public interface Cache {
        Chunk highway$current(int x,int z);
        void highway$publish(int x,int z,Chunk snapshot);
    }

    public static byte[] encode(Chunk chunk,Entry entry) throws IOException {
        var data = ExtendedChunk.of(chunk);
        if (data==null || !entry.layout().equals(data.layout)) throw new IOException("Wrong worldgen layout");
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.write(HexFormat.of().parseHex(data.layout.configDigest()));
        out.writeByte(data.heights.sectionCount());
        var states = RuntimeStates.get();
        int[] indices = new int[4096];
        for (int n=0;n<data.heights.sectionCount();n++) {
            int sy = data.heights.getSectionYFromSectionIndex(n);
            out.writeInt(sy);
            var section = chunk.storageArrays[n];
            var access = (WideSection)(Object)section;
            var palette = new LinkedHashMap<Integer,Integer>();
            for (int i=0;i<4096;i++) {
                int id = states.encode(access.highway$state(i&15,i>>8,(i>>4)&15));
                indices[i] = palette.computeIfAbsent(id,k -> palette.size());
            }
            out.writeShort(palette.size());
            for (int id : palette.keySet()) out.writeInt(id);
            var storage = new SimpleBitStorage(palette.size(),null);
            for (int i=0;i<4096;i++) storage.set(i,indices[i]);
            for (int word : storage.getRaw()) out.writeInt(word);
            for (int y=0;y<16;y++) for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                int sky = data.layout.hasSkyLight() ? section.getExtSkylightValue(x,y,z) : 0;
                out.writeByte(sky<<4 | section.getExtBlocklightValue(x,y,z));
            }
        }
        writeBiomes(out,chunk,entry);
        for (int height : chunk.heightMap) out.writeInt(height);
        for (int height : chunk.precipitationHeightMap) out.writeInt(height);
        WorldgenBlockEntities.write(out,chunk,null);
        return bytes.toByteArray();
    }

    public static Chunk decode(World world,int cx,int cz,Entry entry,byte[] bytes) throws IOException {
        var layout = entry.layout();
        var range = layout.physical();
        if (bytes.length>PayloadParts.LIMIT || !layout.equals(ExtendedChunk.layout(world))
                || !world.isChunkWithinBlockDomain(cx,cz)) throw new IOException("Invalid column");
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (!Arrays.equals(in.readNBytes(32),HexFormat.of().parseHex(layout.configDigest()))
                || in.readUnsignedByte()!=range.sectionCount()) throw new IOException("Invalid column layout");
        var chunk = new Chunk(world,cx,cz);
        var data = ExtendedChunk.of(chunk);
        var states = RuntimeStates.get();
        for (int n=0;n<range.sectionCount();n++) {
            int sy = in.readInt();
            if (sy!=range.getSectionYFromSectionIndex(n)) throw new IOException("Unexpected section "+sy);
            int size = in.readUnsignedShort();
            if (size<1 || size>4096) throw new IOException("Invalid section palette");
            var palette = new BlockState[size];
            var seen = new HashSet<Integer>();
            var section = chunk.storageArrays[n];
            try {
                for (int j=0;j<size;j++) {
                    int id = in.readInt();
                    if (!seen.add(id)) throw new IOException("Duplicate state");
                    palette[j] = states.decode(id);
                }
                int[] words = new SimpleBitStorage(size,null).getRaw();
                for (int j=0;j<words.length;j++) words[j] = in.readInt();
                var storage = new SimpleBitStorage(size,words);
                for (int i=0;i<4096;i++) {
                    int x=i&15, z=(i>>4)&15, y=i>>8;
                    var state = palette[storage.get(i)];
                    if (!state.isAir()) data.set(x,sy*16+y,z,state);
                    int light = in.readUnsignedByte();
                    section.setExtBlocklightValue(x,y,z,light&15);
                    if (layout.hasSkyLight()) section.getSkylightArray().set(x,y,z,light>>4);
                    else if (light>15) throw new IOException("Unexpected skylight");
                }
            } catch (IllegalArgumentException ex) { throw new IOException("Invalid section "+sy,ex); }
        }
        readBiomes(in,entry,data.biomes,chunk.getBiomeArray());
        for (int[] map : List.of(chunk.heightMap,chunk.precipitationHeightMap)) {
            for (int i=0;i<map.length;i++) {
                int height = in.readInt();
                if (height<range.minY() || height>range.endY()) throw new IOException("Invalid column height");
                map[i] = height;
            }
        }
        var displays = WorldgenBlockEntities.read(in,chunk,null);
        if (in.available()!=0) throw new IOException("Trailing column data");
        displays.forEach(chunk::addTileEntity);
        return chunk;
    }

    static void writeBiomes(DataOutput out,Chunk chunk,Entry entry) throws IOException {
        var data = ExtendedChunk.of(chunk);
        var ids = new HashMap<Identifier,Integer>();
        for (var key : entry.biomes().keySet()) ids.put(key,ids.size());
        for (var biome : data.biomes) {
            var id = ids.get(biome);
            if (id==null) throw new IOException("Unknown noise biome "+biome);
            out.writeInt(id);
        }
        out.write(chunk.getBiomeArray());
    }

    static void readBiomes(DataInput in,Entry entry,Identifier[] logical,byte[] projected) throws IOException {
        var keys = List.copyOf(entry.biomes().keySet());
        for (int i=0;i<logical.length;i++) {
            int id = in.readInt();
            if (id<0 || id>=keys.size()) throw new IOException("Unknown biome "+id);
            logical[i] = keys.get(id);
        }
        var projections = new HashSet<>(entry.biomes().values());
        in.readFully(projected);
        for (byte b : projected)
            if (!projections.contains(b&255)) throw new IOException("Unknown biome projection");
    }
}
