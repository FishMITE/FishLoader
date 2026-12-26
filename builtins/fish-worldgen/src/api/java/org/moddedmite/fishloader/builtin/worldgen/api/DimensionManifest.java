package org.moddedmite.fishloader.builtin.worldgen.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;
import java.util.function.Function;

/** Shared allocation policy for the offline registry and the R196 host. */
public final class DimensionManifest {
    private DimensionManifest() {}

    // All supported dimensions share this storage layout. Reject any other version or layout.
    private static final String HEADER = "fish-dimensions-v1\tanvil:0:256:skylight\n";

    private static <K> String encode(Map<K,Integer> bindings) {
        var body = new StringBuilder(HEADER);
        bindings.forEach((key,id) -> body.append(id).append('\t').append(key).append('\n'));
        var crc = new CRC32();
        crc.update(body.toString().getBytes(StandardCharsets.UTF_8));
        return body.append("crc32\t").append(crc.getValue()).append('\n').toString();
    }

    public static synchronized <K> Map<K,Integer> allocate(Path save, Set<K> active,
                                                         Set<Integer> occupied, Function<String,K> parse) throws IOException {
        Path file = save.resolve("fish-dimensions.tsv");
        var bindings = new TreeMap<K,Integer>(Comparator.comparing(Object::toString));
        var used = new HashSet<>(occupied);
        String previous = "";
        if (!Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 1048576)
                throw new IOException("Invalid dimension manifest "+file);
            previous = Files.readString(file);
            try {
                var lines = previous.lines().toList();
                for (int i = 1; i < lines.size()-1; i++) {
                    var fields = lines.get(i).split("\\t",-1);
                    if (fields.length != 2) throw new IOException("Invalid dimension entry "+file);
                    int id = Integer.parseInt(fields[0]);
                    if (id < 2 || id > 127 || !used.add(id) || bindings.put(parse.apply(fields[1]),id) != null)
                        throw new IOException("Conflicting dimension entry "+lines.get(i)+" in "+file);
                }
            } catch (RuntimeException e) {
                throw new IOException("Invalid dimension manifest "+file,e);
            }
            if (!encode(bindings).equals(previous)) throw new IOException("Corrupt or incompatible "+file);
        }
        for (int id = 2; id <= 127; id++) {
            Path dir = save.resolve("DIM"+id);
            if (!Files.notExists(dir,LinkOption.NOFOLLOW_LINKS) && !occupied.contains(id)
                    && (!used.contains(id) || !Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)))
                throw new IOException("Unbound or unsafe dimension directory "+dir);
        }
        var result = new LinkedHashMap<K,Integer>();
        int next = 2;
        for (var key : active.stream().sorted(Comparator.comparing(Object::toString)).toList()) {
            if (!bindings.containsKey(key)) {
                while (used.contains(next) && next <= 127) next++;
                if (next > 127) throw new IOException("No free dimension ID for "+key);
                bindings.put(key,next++);
            }
            result.put(key,bindings.get(key));
        }
        String content = encode(bindings);
        if (content.getBytes(StandardCharsets.UTF_8).length > 1048576)
            throw new IOException("Dimension manifest too large");
        if (!bindings.isEmpty() && !content.equals(previous)) {
            var temp = Files.createTempFile(save,"fish-dimensions-", ".tmp");
            try {
                Files.writeString(temp,content);
                Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        return Map.copyOf(result);
    }
}
