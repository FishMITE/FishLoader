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

    private static final String VERSIONED = "fish-dimensions-v5\n";
    private static final String HEADER = "fish-dimensions-v4\n";
    private static final String LEGACY = "fish-dimensions-v3\n";

    public enum UpgradePolicy { KEEP_EXISTING, NEW_CHUNKS_ONLY, MIGRATE }

    /** Identity of the generation pass, independent of the storage format and chunk revision. */
    public record Generation(int generationVersion, int configVersion, String configDigest) {
        public Generation {
            if (generationVersion<0 || configVersion<0 || !configDigest.matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("Invalid generation identity");
        }

        private String fields() { return generationVersion+":"+configVersion+":"+configDigest; }

        private static Generation parse(String text) {
            var parts = text.split(":",-1);
            if (parts.length!=3) throw new IllegalArgumentException("Invalid generation identity");
            return new Generation(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),parts[2]);
        }
    }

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

        public Generation identity() { return new Generation(generationVersion,configVersion,configDigest); }

        public boolean compatibleWith(Layout next) {
            return physical.equals(next.physical) && generation.equals(next.generation)
                    && logicalHeight==next.logicalHeight && hasSkyLight==next.hasSkyLight
                    && hasCeiling==next.hasCeiling && projectionY==next.projectionY
                    && generatorKey.equals(next.generatorKey) && generationVersion<=next.generationVersion
                    && configVersion<=next.configVersion;
        }

        private String fields() {
            return physical.minY()+"\t"+physical.height()+"\t"+generation.minY()+"\t"+generation.height()
                    +"\t"+logicalHeight+"\t"+(hasSkyLight ? 1 : 0)+"\t"+(hasCeiling ? 1 : 0)+"\t"+projectionY
                    +"\t"+generatorKey+"\t"+generationVersion+"\t"+configVersion+"\t"+configDigest;
        }
    }

    /** Persistent identity. An empty snapshot denotes a code-only generator. */
    public record Entry(int id, Layout layout, boolean named, String snapshot, List<Generation> history) {
        public Entry(int id, Layout layout, boolean named, String snapshot) {
            this(id,layout,named,snapshot,List.of());
        }
        public Entry {
            history = List.copyOf(history);
            var seen = new HashSet<Generation>();
            var newer = layout.identity();
            seen.add(newer);
            for (var older : history.reversed()) {
                if (!seen.add(older) || older.generationVersion>newer.generationVersion || older.configVersion>newer.configVersion)
                    throw new IllegalArgumentException("Invalid dimension history");
                newer = older;
            }
            if (id<2 || id>127 || (!snapshot.isEmpty() && !snapshot.equals(layout.configDigest())))
                throw new IllegalArgumentException("Invalid dimension entry");
        }

        public boolean accepts(Generation identity) {
            return layout.identity().equals(identity) || history.contains(identity);
        }

        private Entry upgrade(Layout next, String hash) throws IOException {
            if (!layout.compatibleWith(next) || snapshot.isEmpty()!=hash.isEmpty())
                throw new IOException("Dimension migration required for ID "+id);
            var previous = new ArrayList<>(history);
            previous.remove(next.identity());
            previous.add(layout.identity());
            return new Entry(id,next,named,hash,previous);
        }

        public Path directory(Path save, Object key) throws IOException {
            if (!named) return checked(save.resolve("DIM"+id));
            String name = key.toString();
            if (!name.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IOException("Invalid key "+key);
            Path path = checked(save.resolve("dimensions"));
            for (String part : name.split("[:/]",-1)) {
                if (part.isEmpty() || part.endsWith(".")) throw new IOException("Unsafe dimension path "+key);
                path = checked(path.resolve(part));
            }
            return path;
        }

        private static Path checked(Path dir) throws IOException {
            if (!Files.notExists(dir, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Unsafe dimension directory "+dir);
            return dir;
        }
    }

    private static <K> String encode(Map<K,Entry> entries, String header) {
        var body = new StringBuilder(header);
        entries.forEach((key,e) -> {
            body.append(e.id).append('\t').append(key).append('\t').append(e.layout.fields());
            if (!header.equals(LEGACY)) body.append('\t').append(e.named ? "named" : "legacy").append('\t').append(e.snapshot);
            if (header.equals(VERSIONED)) body.append('\t').append(String.join(",",
                    e.history.stream().map(Generation::fields).toList()));
            body.append('\n');
        });
        var crc = new CRC32();
        crc.update(body.toString().getBytes(StandardCharsets.UTF_8));
        return body.append("crc32\t").append(crc.getValue()).append('\n').toString();
    }

    public static final class Plan<K> {
        private final Map<K,Integer> ids;
        private final Map<K,Entry> entries;
        private final Path file;
        private final String before, after;
        private Plan(Map<K,Integer> ids, Map<K,Entry> entries, Path file, String before, String after) {
            this.ids = Map.copyOf(ids);
            this.entries = Map.copyOf(entries);
            this.file = file;
            this.before = before;
            this.after = after;
        }
        /** Only dimensions with a runtime factory. */
        public Map<K,Integer> ids() { return ids; }
        /** Includes offline entries, whose IDs and directories remain reserved. */
        public Map<K,Entry> entries() { return entries; }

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

    /** A single verified read is used for both factory discovery and the eventual commit. */
    public static final class Catalog<K> {
        private final Path save;
        private final String before;
        private final Function<String,K> parse;
        private final Map<K,Entry> entries;
        private final Set<Integer> used;

        private Catalog(Path save, Set<Integer> occupied, Function<String,K> parse) throws IOException {
            this.save = save;
            this.parse = parse;
            var file = save.resolve("fish-dimensions.tsv");
            before = read(file);
            var found = new TreeMap<K,Entry>(Comparator.comparing(Object::toString));
            used = new HashSet<>(occupied);
            var numeric = new HashSet<Integer>();
            if (!before.isEmpty()) {
                boolean legacy = before.startsWith(LEGACY);
                boolean versioned = before.startsWith(VERSIONED);
                if (!legacy && !versioned && !before.startsWith(HEADER)) throw new IOException("Unsupported dimension manifest "+file);
                try {
                    var lines = before.lines().toList();
                    for (int i=1; i<lines.size()-1; i++) {
                        var f = lines.get(i).split("\t",-1);
                        if (f.length!=(legacy ? 14 : versioned ? 17 : 16)) throw new IOException("Invalid dimension entry "+file);
                        int id = Integer.parseInt(f[0]);
                        K key = parse.apply(f[1]);
                        var layout = new Layout(new HeightRange(Integer.parseInt(f[2]),Integer.parseInt(f[3])),
                                new HeightRange(Integer.parseInt(f[4]),Integer.parseInt(f[5])),Integer.parseInt(f[6]),
                                f[7].equals("1"),f[8].equals("1"),Integer.parseInt(f[9]),f[10],
                                Integer.parseInt(f[11]),Integer.parseInt(f[12]),f[13]);
                        List<Generation> history = versioned && !f[16].isEmpty()
                                ? Arrays.stream(f[16].split(",",-1)).map(Generation::parse).toList() : List.of();
                        var entry = new Entry(id,layout,!legacy && f[14].equals("named"),legacy ? "" : f[15],history);
                        if (!used.add(id) || found.put(key,entry)!=null)
                            throw new IOException("Conflicting dimension entry "+key+" in "+file);
                        if (!entry.named) numeric.add(id);
                        entry.directory(save,key);
                    }
                } catch (RuntimeException e) {
                    throw new IOException("Invalid dimension manifest "+file,e);
                }
                if (!encode(found,legacy ? LEGACY : versioned ? VERSIONED : HEADER).equals(before)) throw new IOException("Corrupt or incompatible "+file);
            }
            for (int id=2; id<=127; id++) {
                Path dir = save.resolve("DIM"+id);
                if (!Files.notExists(dir,LinkOption.NOFOLLOW_LINKS) && !occupied.contains(id) && !numeric.contains(id))
                    throw new IOException("Unbound dimension directory "+dir);
            }
            entries = Map.copyOf(found);
        }

        public Map<K,Entry> entries() { return entries; }

        /** Only for a staged offline copy, after every region has been converted and verified. */
        public Plan<K> migration(K key, Layout next, String snapshot) throws IOException {
            var old = entries.get(key);
            if (old==null || old.snapshot.isEmpty()!=snapshot.isEmpty()
                    || old.layout.projectionY!=next.projectionY
                    || next.configVersion<old.layout.configVersion || next.generationVersion<old.layout.generationVersion
                    || !old.layout.equals(next) && old.accepts(next.identity()))
                throw new IOException("Invalid migration target "+key);
            var previous = new ArrayList<>(old.history);
            if (!old.layout.equals(next)) previous.add(old.layout.identity());
            var all = new TreeMap<K,Entry>(Comparator.comparing(Object::toString));
            all.putAll(entries);
            all.put(key,new Entry(old.id,next,old.named,snapshot,previous));
            var content = encode(all,VERSIONED);
            if (content.getBytes(StandardCharsets.UTF_8).length>1048576) throw new IOException("Dimension manifest too large");
            return new Plan<>(Map.of(key,old.id),all,save.resolve("fish-dimensions.tsv"),before,content);
        }

        public Plan<K> reconcile(Map<K,Layout> active, Map<K,String> snapshots) throws IOException {
            return reconcile(active,snapshots,Set.of());
        }

        public Plan<K> reconcile(Map<K,Layout> active, Map<K,String> snapshots, Set<K> upgrade) throws IOException {
            for (var pair : snapshots.entrySet()) {
                var saved = entries.get(pair.getKey());
                var current = active.get(pair.getKey());
                if (saved!=null && !upgrade.contains(pair.getKey()) ? !saved.snapshot.equals(pair.getValue())
                        : current==null || !current.configDigest.equals(pair.getValue()))
                    throw new IOException("Unexpected dimension snapshot for "+pair.getKey());
            }
            return allocate(active,snapshots,true,upgrade);
        }

        private Plan<K> allocate(Map<K,Layout> active, Map<K,String> snapshots, boolean named, Set<K> upgrade) throws IOException {
            var all = new TreeMap<K,Entry>(Comparator.comparing(Object::toString));
            all.putAll(entries);
            var result = new LinkedHashMap<K,Integer>();
            int next = 2;
            for (var key : active.keySet().stream().sorted(Comparator.comparing(Object::toString)).toList()) {
                if (key.toString().isEmpty() || key.toString().chars().anyMatch(Character::isISOControl)
                        || !parse.apply(key.toString()).equals(key)) throw new IOException("Invalid dimension key "+key);
                var entry = all.get(key);
                if (entry==null) {
                    while (next<=127 && used.contains(next)) next++;
                    if (next>127) throw new IOException("No free dimension ID for "+key);
                    entry = new Entry(next++,active.get(key),named,snapshots.getOrDefault(key,""));
                    if (!Files.notExists(entry.directory(save,key),LinkOption.NOFOLLOW_LINKS))
                        throw new IOException("Unbound dimension directory for "+key);
                    all.put(key,entry);
                } else if (!entry.layout.equals(active.get(key))) {
                    if (!upgrade.contains(key)) throw new IOException("Changed generation identity for "+key);
                    entry = entry.upgrade(active.get(key),snapshots.getOrDefault(key,""));
                    all.put(key,entry);
                }
                result.put(key,entry.id);
            }
            // A dimension may never own a subtree of another dimension (including its region/).
            var paths = new HashSet<Path>();
            for (var pair : all.entrySet()) {
                var path = pair.getValue().directory(save,pair.getKey());
                for (var other : paths) if (path.startsWith(other) || other.startsWith(path))
                    throw new IOException("Overlapping dimension paths "+path+" and "+other);
                paths.add(path);
            }
            boolean versioned = before.startsWith(VERSIONED) || all.values().stream().anyMatch(e -> !e.history.isEmpty());
            boolean legacy = !before.startsWith(HEADER) && all.values().stream().noneMatch(e -> e.named || !e.snapshot.isEmpty());
            String content = all.isEmpty() ? before : encode(all,versioned ? VERSIONED : legacy ? LEGACY : HEADER);
            if (content.getBytes(StandardCharsets.UTF_8).length>1048576) throw new IOException("Dimension manifest too large");
            return new Plan<>(result,all,save.resolve("fish-dimensions.tsv"),before,content);
        }
    }

    public static <K> Catalog<K> load(Path save, Set<Integer> occupied, Function<String,K> parse) throws IOException {
        return new Catalog<>(save,occupied,parse);
    }

    /** Strict legacy allocator for offline validators which require a complete set of definitions. */
    public static <K> Plan<K> plan(Path save, Map<K,Layout> layouts, Set<Integer> occupied,
                                   Function<String,K> parse) throws IOException {
        var catalog = load(save,occupied,parse);
        if (!layouts.keySet().containsAll(catalog.entries.keySet())) throw new IOException("Missing dimension factory");
        return catalog.allocate(layouts,Map.of(),false,Set.of());
    }
}
