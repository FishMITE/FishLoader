package org.moddedmite.fishloader.builtin.highway.api.dimensions;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;
import java.util.function.Function;

/** Shared allocation policy for the offline registry and the R196 host. */
public final class DimensionManifest {
    private DimensionManifest() {}

    private static final String HEADER = "fish-dimensions-v3\n";

    public record Layout(HeightRange physical, HeightRange generation, int logicalHeight, boolean hasSkyLight,
                         boolean hasCeiling, int projectionY, String generatorKey, int generationVersion,
                         int configVersion, String configDigest) {
        public Layout {
            if (((physical.minY() | physical.height() | generation.minY() | generation.height()) & 15) != 0
                    || physical.getSectionsCount() > 32 || physical.minY() < -2032 || physical.endY() > 2032
                    || !physical.contains(generation.minY()) || !physical.contains(generation.getMaxY())
                    || !physical.contains(projectionY) || logicalHeight < 0 || logicalHeight > physical.height()
                    || generationVersion < 0 || configVersion < 0 || !generatorKey.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                    || !configDigest.matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("Invalid dimension layout for "+generatorKey);
        }

        private String fields() {
            return physical.minY()+"\t"+physical.height()+"\t"+generation.minY()+"\t"+generation.height()
                    +"\t"+logicalHeight+"\t"+(hasSkyLight ? 1 : 0)+"\t"+(hasCeiling ? 1 : 0)+"\t"+projectionY
                    +"\t"+generatorKey+"\t"+generationVersion+"\t"+configVersion+"\t"+configDigest;
        }
    }

    private static <K> String encode(Map<K,Integer> bindings, Map<K,Layout> layouts) {
        var body = new StringBuilder(HEADER);
        bindings.forEach((key,id) -> {
            body.append(id).append('\t').append(key);
            body.append('\t').append(layouts.get(key).fields());
            body.append('\n');
        });
        var crc = new CRC32();
        crc.update(body.toString().getBytes(StandardCharsets.UTF_8));
        return body.append("crc32\t").append(crc.getValue()).append('\n').toString();
    }

    public static final class Plan<K> {
        private final Map<K,Integer> ids;
        private final Path file;
        private final String before, after;
        private Plan(Map<K,Integer> ids, Path file, String before, String after) {
            this.ids = Map.copyOf(ids);
            this.file = file;
            this.before = before;
            this.after = after;
        }
        public Map<K,Integer> ids() { return ids; }

        /** Caller holds the save session lock. Reject a stale plan, even for a no-op. */
        public void commit() throws IOException {
            synchronized (DimensionManifest.class) {
                if (!read(file).equals(before)) throw new IOException("Stale dimension plan "+file);
                if (after.equals(before)) return;
                var temp = Files.createTempFile(file.getParent(),"fish-dimensions-", ".tmp");
                try {
                    Files.writeString(temp,after);
                    Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
        }
    }

    private static String read(Path file) throws IOException {
        if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) return "";
        if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file)>1048576 || Files.size(file)==0)
            throw new IOException("Invalid dimension manifest "+file);
        return Files.readString(file);
    }

    public static <K> Plan<K> plan(Path save, Map<K,Layout> layouts, Set<Integer> occupied,
                                   Function<String,K> parse) throws IOException {
        layouts = Map.copyOf(layouts);
        Path file = save.resolve("fish-dimensions.tsv");
        var bindings = new TreeMap<K,Integer>(Comparator.comparing(Object::toString));
        var used = new HashSet<>(occupied);
        String previous = read(file);
        if (!previous.isEmpty()) {
            if (!previous.startsWith(HEADER)) throw new IOException("Unsupported dimension manifest "+file);
            try {
                var lines = previous.lines().toList();
                for (int i = 1; i < lines.size()-1; i++) {
                    var fields = lines.get(i).split("\t",-1);
                    if (fields.length!=14)
                        throw new IOException("Invalid dimension entry "+file);
                    int id = Integer.parseInt(fields[0]);
                    K key = parse.apply(fields[1]);
                    if (id < 2 || id > 127 || !used.add(id) || bindings.put(key,id) != null)
                        throw new IOException("Conflicting dimension entry "+lines.get(i)+" in "+file);
                    Layout layout = layouts.get(key);
                    if (layout == null || !lines.get(i).equals(id+"\t"+key+"\t"+layout.fields()))
                        throw new IOException("Missing factory or changed generation identity for "+key+" in "+file);
                }
            } catch (RuntimeException e) {
                throw new IOException("Invalid dimension manifest "+file,e);
            }
            if (!encode(bindings,layouts).equals(previous)) throw new IOException("Corrupt or incompatible "+file);
        }
        for (int id = 2; id <= 127; id++) {
            Path dir = save.resolve("DIM"+id);
            if (!Files.notExists(dir,LinkOption.NOFOLLOW_LINKS) && !occupied.contains(id)
                    && (!used.contains(id) || !Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)))
                throw new IOException("Unbound or unsafe dimension directory "+dir);
        }
        var result = new LinkedHashMap<K,Integer>();
        int next = 2;
        for (var key : layouts.keySet().stream().sorted(Comparator.comparing(Object::toString)).toList()) {
            if (key.toString().isEmpty() || key.toString().chars().anyMatch(Character::isISOControl)
                    || !parse.apply(key.toString()).equals(key)) throw new IOException("Invalid dimension key "+key);
            if (!bindings.containsKey(key)) {
                while (used.contains(next) && next <= 127) next++;
                if (next > 127) throw new IOException("No free dimension ID for "+key);
                bindings.put(key,next++);
            }
            result.put(key,bindings.get(key));
        }
        String content = bindings.isEmpty() ? previous : encode(bindings,layouts);
        if (content.getBytes(StandardCharsets.UTF_8).length > 1048576)
            throw new IOException("Dimension manifest too large");
        return new Plan<>(result,file,previous,content);
    }
}
