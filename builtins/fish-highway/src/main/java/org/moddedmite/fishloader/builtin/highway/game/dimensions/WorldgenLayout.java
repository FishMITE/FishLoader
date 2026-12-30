package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.io.*;
import java.util.*;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Immutable per-connection table. Dictionary indices follow logical key order, independent of host slots. */
public record WorldgenLayout(Map<Integer,Entry> dimensions) {
    private static final StreamCodec<StreamCodec.IO,String> KEY = ByteBufCodecs.ioStringUtf8(512);
    public record Entry(Identifier key, Layout layout, SortedMap<Identifier,Integer> biomes) {
        public Entry {
            Objects.requireNonNull(key);
            Objects.requireNonNull(layout);
            if (biomes.isEmpty() || biomes.values().stream().anyMatch(i -> i < 0 || i >= 255))
                throw new IllegalArgumentException("Invalid biome projections for "+key);
            biomes = Collections.unmodifiableSortedMap(new TreeMap<>(biomes));
        }
        List<Integer> projections() { return List.copyOf(new TreeSet<>(biomes.values())); }
    }

    public WorldgenLayout {
        var keys = new HashSet<Identifier>();
        dimensions.forEach((id,entry) -> {
            if (id < 2 || id > 127 || !keys.add(entry.key))
                throw new IllegalArgumentException("Invalid dimension "+id);
        });
        dimensions = Collections.unmodifiableMap(new TreeMap<>(dimensions));
    }

    public static WorldgenLayout snapshot() {
        var active = Dimensions.layout();
        var result = new TreeMap<Integer,Entry>();
        if (active != null) for (int id : active.ids()) {
            var key = active.keys().get(id);
            var factory = active.factories().get(key);
            result.put(id,new Entry(key,factory.layout(),factory.projections()));
        }
        return new WorldgenLayout(result);
    }

    public byte[] encode(byte[] registry) throws IOException {
        if (registry.length != 32) throw new IOException("Invalid registry digest");
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        var io = StreamCodec.IO.writing(out);
        out.write(registry);
        out.writeByte(dimensions.size());
        for (var pair : dimensions.entrySet()) {
            var e = pair.getValue();
            var l = e.layout;
            out.writeByte(pair.getKey());
            KEY.encode(io,e.key.toString());
            out.writeInt(l.physical().minY());
            out.writeInt(l.physical().height());
            out.writeInt(l.generation().minY());
            out.writeInt(l.generation().height());
            out.writeInt(l.logicalHeight());
            out.writeByte((l.hasSkyLight()?1:0) | (l.hasCeiling()?2:0));
            out.writeInt(l.projectionY());
            KEY.encode(io,l.generatorKey());
            out.writeInt(l.generationVersion());
            out.writeInt(l.configVersion());
            out.write(HexFormat.of().parseHex(l.configDigest()));
            ByteBufCodecs.IO_VAR_INT.encode(io,e.biomes.size());
            for (var biome : e.biomes.entrySet()) {
                KEY.encode(io,biome.getKey().toString());
                out.writeByte(biome.getValue());
                if (bytes.size() > 1 << 20) throw new IOException("Worldgen layout exceeds 1 MiB");
            }
        }
        return bytes.toByteArray();
    }

    private static Identifier key(StreamCodec.IO io) throws IOException {
        String name = KEY.decode(io);
        var key = Identifier.tryParse(name);
        if (key == null || !name.equals(key.toString())) throw new IOException("Invalid worldgen key");
        return key;
    }

    public static WorldgenLayout decode(byte[] bytes, byte[] registry) throws IOException {
        if (bytes.length > 1 << 20 || registry.length != 32) throw new IOException("Invalid layout size");
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            var io = StreamCodec.IO.reading(in);
            if (!Arrays.equals(in.readNBytes(32),registry)) throw new IOException("Worldgen registry mismatch");
            var entries = new TreeMap<Integer,Entry>();
            for (int left=in.readUnsignedByte(); left>0; left--) {
                int id = in.readUnsignedByte();
                var name = key(io);
                var physical = new HeightRange(in.readInt(),in.readInt());
                var generation = new HeightRange(in.readInt(),in.readInt());
                int logical = in.readInt(), flags = in.readUnsignedByte();
                if (flags > 3) throw new IOException("Invalid dimension flags");
                var layout = new Layout(physical,generation,logical,(flags&1)!=0,(flags&2)!=0,in.readInt(),
                        key(io).toString(),in.readInt(),in.readInt(),HexFormat.of().formatHex(in.readNBytes(32)));
                int count = ByteBufCodecs.IO_VAR_INT.decode(io);
                if (count <= 0 || count > in.available()/5) throw new IOException("Invalid biome count");
                var biomes = new TreeMap<Identifier,Integer>();
                for (int j=0;j<count;j++) {
                    var biome = key(io);
                    if (!biomes.isEmpty() && biome.compareTo(biomes.lastKey()) <= 0)
                        throw new IOException("Unordered biome dictionary");
                    biomes.put(biome,in.readUnsignedByte());
                }
                if (entries.put(id,new Entry(name,layout,biomes)) != null) throw new IOException("Duplicate dimension");
            }
            if (in.available()!=0 || entries.isEmpty()) throw new IOException("Invalid worldgen layout");
            return new WorldgenLayout(entries);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid worldgen layout",ex);
        }
    }
}
