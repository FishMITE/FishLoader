package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import java.io.*;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;

/** Version 2 carries per-world visuals and host projections. Geometry arrives during configuration. Chunk bytes carry host biome IDs. */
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
            int skyByte = switch (env.skybox()) {
                case "none" -> 0;
                case "overworld" -> 1;
                case "end" -> 2;
                default -> throw new IOException("Invalid skybox " + env.skybox());
            };
            out.writeByte(skyByte);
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
        WorldgenLayout.snapshot().dimensions().forEach((id,e) -> entries.put(id,
                new Entry(e.key(),e.projections(),layout.factories().get(e.key()).environment())));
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
            String skybox = switch (sky) {
                case 0 -> "none";
                case 1 -> "overworld";
                case 2 -> "end";
                default -> throw new IOException("Invalid skybox");
            };
            try {
                env = new DimensionEnvironment(skybox,in.readFloat(),in.readInt(),in.readInt(),in.readFloat());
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

    private WorldgenLayout negotiated;

    public DimensionLogin bind(WorldgenLayout table) {
        if (table == null && entries.isEmpty()) return this;
        if (table == null || !table.dimensions().keySet().equals(entries.keySet()))
            throw new IllegalStateException("Missing or mismatched worldgen layout");
        entries.forEach((id,e) -> {
            var other = table.dimensions().get(id);
            if (!e.key.equals(other.key()) || !e.biomes.equals(other.projections()))
                throw new IllegalStateException("Worldgen projection mismatch for "+id);
        });
        negotiated = table;
        return this;
    }

    public List<Identifier> dimensionKeys() {
        return entries.values().stream().map(Entry::key).sorted().toList();
    }

    public int size() { return encoded.length; }
    public void write(DataOutput out) throws IOException { out.write(encoded); }

    public WorldProvider provider(int id) {
        if (id>=-2 && id<=1) return WorldProvider.getProviderForDimension(id);
        var entry = entries.get(id);
        if (entry==null || negotiated==null) throw new IllegalArgumentException("Unmapped dimension "+id);
        return new Dimensions.Provider(id,entry.key,null,BiomeGenBase.biomeList[entry.biomes.getFirst()],entry.environment,negotiated.dimensions().get(id).layout());
    }
}
