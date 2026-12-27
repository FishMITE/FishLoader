package org.moddedmite.fishloader.builtin.dimensions.game;

import org.moddedmite.fishloader.builtin.worldgen.api.DimensionEnvironment;
import java.io.*;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;

/** Version 2 carries per-world visuals with fixed geometry: Y 0..255, skylight, no ceiling. Chunk bytes carry host biome IDs. */
public final class DimensionLogin {
    public interface Access {
        DimensionLogin dimensions$table();
    }

    private record Entry(Identifier key, List<Integer> biomes, DimensionEnvironment environment) {}
    private final Map<Integer,Entry> entries;
    private final byte[] encoded;

    private DimensionLogin(Map<Integer,Entry> entries) throws IOException {
        this.entries = Map.copyOf(entries);
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeByte(2);
        out.writeByte(entries.size());
        for (var pair : entries.entrySet()) {
            var entry = pair.getValue();
            String name = entry.key.toString();
            if (name.length()>512 || entry.biomes.isEmpty()) throw new IOException("Invalid dimension "+name);
            out.writeByte(pair.getKey());
            out.writeShort(name.length());
            out.writeBytes(name);
            var env = entry.environment;
            out.writeBoolean(env.sky());
            out.writeFloat(env.ambient());
            out.writeInt(env.skyColor());
            out.writeInt(env.fogColor());
            out.writeFloat(env.sunAngle());
            out.writeByte(entry.biomes.size());
            for (int id : entry.biomes) out.writeByte(id);
        }
        encoded = bytes.toByteArray();
    }

    public static DimensionLogin snapshot() {
        var layout = Dimensions.layout();
        var entries = new TreeMap<Integer,Entry>();
        if (layout != null) layout.keys().forEach((id,key) -> {
            var ids = new TreeSet<Integer>();
            for (var biome : layout.factories().get(key).clientBiomes()) {
                int slot = biome.biomeID;
                if (slot<0 || slot>=255 || BiomeGenBase.biomeList[slot]!=biome)
                    throw new IllegalStateException("Invalid biome in "+key);
                ids.add(slot);
            }
            entries.put(id,new Entry(key,List.copyOf(ids),layout.factories().get(key).environment()));
        });
        try { return new DimensionLogin(entries); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public static DimensionLogin read(DataInput in) throws IOException {
        if (in.readUnsignedByte()!=2) throw new IOException("Unsupported dimension protocol");
        int count = in.readUnsignedByte();
        if (count>126) throw new IOException("Too many dimensions");
        var entries = new TreeMap<Integer,Entry>();
        var keys = new HashSet<Identifier>();
        for (int i=0;i<count;i++) {
            int id = in.readUnsignedByte();
            int length = in.readUnsignedShort();
            if (id<2 || id>127 || entries.containsKey(id) || length>512) throw new IOException("Invalid dimension ID "+id);
            byte[] bytes = new byte[length];
            in.readFully(bytes);
            String name = new String(bytes,java.nio.charset.StandardCharsets.US_ASCII);
            var key = Identifier.tryParse(name);
            if (key==null || !name.equals(key.toString()) || !keys.add(key)) throw new IOException("Invalid dimension "+name);
            var ids = new TreeSet<Integer>();
            DimensionEnvironment env;
            int sky = in.readUnsignedByte();
            if (sky>1) throw new IOException("Invalid skybox");
            try {
                env = new DimensionEnvironment(sky==1,in.readFloat(),in.readInt(),in.readInt(),in.readFloat());
            } catch (IllegalArgumentException e) {
                throw new IOException("Invalid environment for "+name,e);
            }
            for (int left=in.readUnsignedByte();left>0;left--) {
                int slot = in.readUnsignedByte();
                if (slot==255 || BiomeGenBase.biomeList[slot]==null || !ids.add(slot))
                    throw new IOException("Invalid biome "+slot+" in "+key);
            }
            entries.put(id,new Entry(key,List.copyOf(ids),env));
        }
        return new DimensionLogin(entries);
    }

    public List<Identifier> dimensionKeys() {
        return entries.values().stream().map(Entry::key).sorted().toList();
    }

    public int size() { return encoded.length; }
    public void write(DataOutput out) throws IOException { out.write(encoded); }

    public WorldProvider provider(int id) {
        if (id>=-2 && id<=1) return WorldProvider.getProviderForDimension(id);
        var entry = entries.get(id);
        if (entry==null) throw new IllegalArgumentException("Unmapped dimension "+id);
        return new Dimensions.Provider(id,entry.key,null,BiomeGenBase.biomeList[entry.biomes.getFirst()],entry.environment);
    }
}
