package org.moddedmite.fishloader.builtin.highway.game.worldgen.structure;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiFunction;
import java.util.zip.GZIPInputStream;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Named, gzip-compressed Java structure NBT. Only simple block templates are supported. */
public final class TemplateNbt {
    private final DataInputStream input;
    private int remaining = 500_000;

    private TemplateNbt(byte[] data) {
        input = new DataInputStream(new ByteArrayInputStream(data));
    }

    public static <S> StructureTemplate<S> read(Path file, BiFunction<Identifier,Map<String,String>,S> states) throws IOException {
        try (var stream = Files.newInputStream(file)) {
            return read(stream,states);
        } catch (IOException | RuntimeException e) {
            throw new IOException(file+": "+e.getMessage(),e);
        }
    }

    public static <S> StructureTemplate<S> read(InputStream stream, BiFunction<Identifier,Map<String,String>,S> states) throws IOException {
        try (var gzip = new GZIPInputStream(stream)) {
            int limit = 8 * 1024 * 1024;
            byte[] data = gzip.readNBytes(limit+1);
            if (data.length > limit) throw new IOException("Template exceeds 8 MiB");
            return new TemplateNbt(data).decode(states);
        }
    }

    private Object tag(int type, int depth) throws IOException {
        if (--remaining < 0 || depth > 32) throw new IOException("NBT complexity limit");
        return switch (type) {
            case 3 -> input.readInt();
            case 8 -> input.readUTF();
            case 9 -> {
                int child = input.readUnsignedByte(), length = input.readInt();
                if (length < 0 || length > remaining) throw new IOException("Invalid list length");
                var values = new ArrayList<>();
                for (int i=0;i<length;i++) values.add(tag(child,depth+1));
                yield values;
            }
            case 10 -> {
                var map = new HashMap<String,Object>();
                for (int child; (child = input.readUnsignedByte()) != 0;) {
                    String key = input.readUTF();
                    if (map.put(key,tag(child,depth+1)) != null) throw new IOException("Duplicate key "+key);
                }
                yield map;
            }
            default -> throw new IOException("Unsupported NBT tag "+type);
        };
    }

    private static Pos vector(Object value) throws IOException {
        if (!(value instanceof List<?> list) || list.size() != 3) throw new IOException("Expected three coordinates");
        return new Pos((int)list.get(0),(int)list.get(1),(int)list.get(2));
    }

    private <S> StructureTemplate<S> decode(BiFunction<Identifier,Map<String,String>,S> states) throws IOException {
        if (input.readUnsignedByte() != 10) throw new IOException("Expected root compound");
        input.readUTF();
        var root = (Map<?,?>)tag(10,0);
        if (input.read() != -1 || root.containsKey("palettes")
                || root.containsKey("entities") && !((List<?>)root.get("entities")).isEmpty())
            throw new IOException("Expected one palette, no entities and no trailing data");
        var size = vector(root.get("size"));
        if (size.x()<1 || size.y()<1 || size.z()<1) throw new IOException("Invalid template size");
        var palette = new ArrayList<S>();
        for (var entry : (List<?>)root.get("palette")) {
            var block = (Map<?,?>)entry;
            var properties = new TreeMap<String,String>();
            if (block.containsKey("Properties")) {
                if (!(block.get("Properties") instanceof Map<?,?> values)) throw new IOException("Invalid Properties");
                for (var property : values.entrySet()) {
                    if (!(property.getValue() instanceof String value)) throw new IOException("Invalid property "+property.getKey());
                    properties.put((String)property.getKey(),value);
                }
            }
            var id = Identifier.parse((String)block.get("Name"));
            palette.add(Objects.requireNonNull(states.apply(id,Map.copyOf(properties)),"Missing state "+id));
        }
        var blocks = new ArrayList<StructureTemplate.Block<S>>();
        var occupied = new HashSet<Pos>();
        for (var entry : (List<?>)root.get("blocks")) {
            var block = (Map<?,?>)entry;
            if (block.containsKey("nbt")) throw new IOException("Unsupported block entity");
            var p = vector(block.get("pos"));
            if (p.x()<0 || p.x()>=size.x() || p.y()<0 || p.y()>=size.y() || p.z()<0 || p.z()>=size.z()
                    || !occupied.add(p)) throw new IOException("Invalid block position "+p);
            int index = (int)block.get("state");
            if (index<0 || index>=palette.size()) throw new IOException("Invalid palette index "+index);
            blocks.add(new StructureTemplate.Block<>(p,palette.get(index)));
        }
        return new StructureTemplate<>(blocks,List.of());
    }
}
