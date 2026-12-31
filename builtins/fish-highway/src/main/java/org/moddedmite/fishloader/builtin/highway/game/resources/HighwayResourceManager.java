package org.moddedmite.fishloader.builtin.highway.game.resources;

import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import com.google.gson.stream.JsonReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FileUtil;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent.*;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.api.event.ModEvents;

/** A bounded, immutable-by-construction index of one attempt's server JSON resources. */
public final class HighwayResourceManager implements ResourceManager {
    private final boolean serverLanguages;
    private int languageBytes;
    private HighwayResourceManager(boolean serverLanguages) {
        this.serverLanguages = serverLanguages;
    }

    public static HighwayResourceManager worldgenTags(Map<Identifier, List<String>> stacks) throws IOException {
        var manager = new HighwayResourceManager(false);
        for (var stack : stacks.entrySet()) {
            var id = stack.getKey();
            manager.priority = 0;
            for (var json : stack.getValue()) {
                String pack = "worldgen/" + manager.priority++;
                manager.count(pack);
                manager.add(pack, id.getNamespace() + "/" + id.getPath(), json.getBytes(StandardCharsets.UTF_8));
            }
        }
        return manager;
    }

    private static final int FILE_LIMIT = 8 << 20, TOTAL_LIMIT = 128 << 20, ENTRY_LIMIT = 100_000;

    private final Map<String, IndexedPack> sources = new LinkedHashMap<>();

    private final class IndexedPack extends AbstractPackMetadataResources implements PackResources {
        private final Map<Identifier, byte[]> languages = new TreeMap<>();
        private byte[] metadata;
        private final Map<Identifier, FileResource> files = new TreeMap<>();

        IndexedPack(String name) { super(name, Optional.empty()); }
        public void close() {} // Snapshots own byte arrays, not open files.
        public IoSupplier<InputStream> getRootResource(String... path) {
            return metadata != null && path.length == 1 && PACK_META.equals(path[0])
                    ? () -> new ByteArrayInputStream(metadata) : null;
        }

        public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
            if (type == PackType.CLIENT_RESOURCES) {
                byte[] value = languages.get(id);
                return value == null ? null : () -> new ByteArrayInputStream(value);
            }
            var file = files.get(id);
            return type == PackType.SERVER_DATA && file != null ? file::open : null;
        }
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.SERVER_DATA ? namespaces(files.keySet()) : namespaces(languages.keySet());
        }
        public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
            if (type == PackType.CLIENT_RESOURCES) {
                languages.forEach((id, bytes) -> {
                    if (id.getNamespace().equals(namespace) && (directory.isEmpty() || id.getPath().startsWith(directory + "/")))
                        output.accept(id, () -> new ByteArrayInputStream(bytes));
                });
                return;
            }
            files.forEach((id, file) -> {
                if (id.getNamespace().equals(namespace) && (directory.isEmpty() || id.getPath().startsWith(directory + "/")))
                    output.accept(id, file::open);
            });
        }
    }

    private static Set<String> namespaces(Set<Identifier> keys) {
        return keys.stream().map(Identifier::getNamespace).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Override public Set<String> getNamespaces() { return namespaces(stacks.keySet()); }
    @Override public java.util.stream.Stream<PackResources> listPacks() { return sources.values().stream().map(p -> p); }

    public static final class FileResource extends Resource {
        final String pack;
        final Identifier location;
        final int priority;
        private final byte[] bytes;
        private String decision = "indexed";

        public String decision() { return decision; }
        public void recordCondition(boolean active) { decision = active ? "active" : "condition_false"; }

        FileResource(IndexedPack source, Identifier location, int priority, byte[] bytes) {
            super(source, () -> new ByteArrayInputStream(bytes));
            source.files.put(location, this);
            this.pack = source.packId();
            this.location = location;
            this.priority = priority;
            this.bytes = bytes;
        }

        public Identifier id(String directory) {
            String path = location.getPath();
            return location.withPath(path.substring(directory.length() + 1, path.length() - 5));
        }

        private String hash;
        public String digest() {
            if (hash == null) hash = HexFormat.of().formatHex(DataFiles.digest(bytes));
            return hash;
        }

        public String origin() { return pack + " data/" + location.getNamespace() + "/" + location.getPath(); }
        @Override public String sourcePackId() { return pack; }
        @Override public InputStream open() { return new ByteArrayInputStream(bytes); }

        public com.google.gson.JsonObject readJson() throws IOException {
            try (var reader = reader()) {
                return DataFiles.readObject(reader);
            } catch (IOException | RuntimeException ex) {
                throw new IOException("Invalid JSON in " + origin() + ": " + ex.getMessage(), ex);
            }
        }

        public JsonReader reader() {
            return new JsonReader(new InputStreamReader(open(), StandardCharsets.UTF_8.newDecoder()));
        }
    }

    private final Map<Identifier,List<FileResource>> stacks = new TreeMap<>();
    // Keep only the selected paths, never the JSON buffers or open archives, between reloads.
    public record Root(String pack, Path path, boolean modData) {}
    private final List<Root> selection = new ArrayList<>();
    public List<Root> selection() { return List.copyOf(selection); }

    // Stable R196 projections, also the lowest-priority is_overworld definition.
    public static final List<String> OVERWORLD_BIOMES = List.of(("ocean plains desert windswept_hills forest taiga swamp river frozen_ocean frozen_river " +
                "snowy_plains ice_mountains beach desert_hills forest_hills taiga_hills extreme_hills_edge " +
                "jungle jungle_hills mite:desert_river mite:jungle_river mite:swamp_river").split(" "));

    private void defaults() throws IOException {
        var biomes = new com.google.gson.JsonArray();
        for (var name : OVERWORLD_BIOMES) {
            biomes.add(name);
            var id = Identifier.parse(name);
            var value = new JsonObject();
            value.addProperty("fish:legacy_biome", id.toString());
            add("fish-highway", id.getNamespace() + "/worldgen/biome/" + id.getPath() + ".json",
                    value.toString().getBytes(StandardCharsets.UTF_8));
        }
        add("fish-highway", "minecraft/worldgen/structure/swamp_hut.json",
                "{\"fish:legacy_structure\":\"swamp_hut\"}".getBytes(StandardCharsets.UTF_8));
        var overworld = new JsonObject();
        overworld.add("values", biomes);
        add("fish-highway", "minecraft/tags/worldgen/biome/is_overworld.json",
                overworld.toString().getBytes(StandardCharsets.UTF_8));

        for (var name : List.of("water","lava","swimmable")) {
            var json = new JsonObject();
            var values = new com.google.gson.JsonArray();
            values.add(name.equals("swimmable") ? "minecraft:water" : "minecraft:" + name);
            json.add("values",values);
            add("fish-highway","minecraft/tags/fluid/" + name + ".json",json.toString().getBytes(StandardCharsets.UTF_8));
        }
        for (var entry : net.minecraft.world.damagesource.DamageTypes.builtins().entrySet()) {
            var id = entry.getKey().identifier();
            var json = new JsonObject();
            json.addProperty("message_id", entry.getValue());
            add("fish-highway", id.getNamespace() + "/damage_type/" + id.getPath() + ".json",
                    json.toString().getBytes(StandardCharsets.UTF_8));
        }
        damageTag("is_fire", "in_fire", "on_fire", "lava", "fireball", "unattributed_fireball");
        damageTag("is_projectile", "arrow", "thrown", "fireball", "unattributed_fireball");
        damageTag("is_explosion", "explosion", "player_explosion");
        damageTag("bypasses_armor", "in_fire", "on_fire", "fireball", "unattributed_fireball", "lava",
                "in_wall", "drown", "mite:reverse_drown", "mite:water", "starve", "fall", "out_of_world",
                "generic", "magic", "indirect_magic", "wither", "mite:poison", "mite:divine_lightning", "mite:absolute");
    }

    private void damageTag(String name, String... values) throws IOException {
        var body = new JsonObject();
        var array = new com.google.gson.JsonArray();
        for (var id : values) array.add(Identifier.parse(id).toString());
        body.add("values", array);
        add("fish-highway", "minecraft/tags/damage_type/" + name + ".json",
                body.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static HighwayResourceManager reopen(List<Root> selection) throws IOException {
        var index = new HighwayResourceManager(false);
        index.defaults();
        for (var root : selection) {
            if (root.modData) index.mod(root.pack, root.path);
            else {
                if (root.pack.startsWith("file/")) rejectLink(root.path.getParent());
                index.pack(root.pack, root.path);
            }
        }
        return index;
    }

    private final Set<String> packs = new LinkedHashSet<>();
    private int entries, bytes, priority;

    @Override public List<Resource> getResourceStack(Identifier id) {
        return List.copyOf(stacks.getOrDefault(id, List.of()));
    }

    @Override public Optional<Resource> getResource(Identifier id) {
        var stack = stacks.get(id);
        return stack == null ? Optional.empty() : Optional.of(stack.getLast());
    }

    @Override public Map<Identifier, Resource> listResources(String directory, Selector filter) {
        var result = new TreeMap<Identifier, Resource>();
        listResourceStacks(directory, filter).forEach((id, files) -> result.put(id, files.getLast()));
        return Collections.unmodifiableMap(result);
    }

    @Override public Map<Identifier, List<Resource>> listResourceStacks(String directory, Selector filter) {
        String prefix = directory.isEmpty() ? "" : directory + "/";
        var result = new TreeMap<Identifier, List<Resource>>();
        stacks.forEach((id, files) -> {
            if (id.getPath().startsWith(prefix) && filter.isIncluded(id)) result.put(id, List.copyOf(files));
        });
        return Collections.unmodifiableMap(result);
    }

    public List<FileResource> list(String directory) {
        String prefix = directory + "/";
        return stacks.entrySet().stream().filter(entry -> entry.getKey().getPath().startsWith(prefix))
                .flatMap(entry -> entry.getValue().stream()).sorted(Comparator.comparingInt(r -> r.priority)).toList();
    }

    public void layers(String directory, DataFiles.Consumer consumer, ConditionalOps<JsonElement> ops,
                ConditionDiagnostics report, java.util.function.BiConsumer<Identifier,String> filtered) throws IOException {
        for (var file : list(directory)) read(file, directory, consumer, ops, report, filtered, false);
    }

    // Ordinary mod definitions retain opt-in and duplicate checks. Explicit packs override by path,
    // including when the winning resource is disabled by its conditions.
    public Set<Identifier> definitions(String directory, Set<String> enabled, ConditionDiagnostics report,
                                DataFiles.Consumer consumer) throws IOException {
        return definitions(directory, enabled, report, DataFiles.conditions(true), consumer);
    }

    public Set<Identifier> definitions(String directory, Set<String> enabled, ConditionDiagnostics report,
                                ConditionalOps<JsonElement> ops, DataFiles.Consumer consumer) throws IOException {
        return definitions(directory, enabled, report, ops, false, consumer);
    }

    public Set<Identifier> definitions(String directory, Set<String> enabled, ConditionDiagnostics report,
                                ConditionalOps<JsonElement> ops, boolean baseline, DataFiles.Consumer consumer) throws IOException {
        var mods = new HashSet<String>();
        for (var root : selection) if (root.modData) mods.add(root.pack);
        for (var mod : enabled) if (!selection.isEmpty() && !mods.contains(mod)) throw new IOException("Missing data root for " + mod);
        var skipped = new HashSet<Identifier>();
        for (var stack : stacks.entrySet()) {
            if (!stack.getKey().getPath().startsWith(directory + "/")) continue;
            var selected = new ArrayList<FileResource>();
            for (var file : stack.getValue()) {
                if (mods.contains(file.pack)) {
                    if (!enabled.contains(file.pack)) continue;
                    if (!selected.isEmpty() && !mods.contains(selected.getFirst().pack)) selected.clear();
                } else selected.clear();
                selected.add(file);
            }
            for (var file : selected) {
                read(file, directory, consumer, ops, report, (id, origin) -> skipped.add(id), baseline);
            }
        }
        return skipped;
    }

    private static void read(FileResource file, String directory, DataFiles.Consumer consumer,
                             ConditionalOps<JsonElement> ops, ConditionDiagnostics report,
                             java.util.function.BiConsumer<Identifier,String> filtered, boolean baseline) throws IOException {
        var id = file.id(directory);
        var origin = file.origin();
        try {
            var json = file.readJson();
            if (baseline && CraftingPacks.deferred(json)) return;
            var body = report == null ? ops.filter(json) : report.filter(ops, json, file.pack, directory, id, origin);
            file.recordCondition(body.isPresent());
            if (body.isPresent()) consumer.accept(id, origin, body.get().getAsJsonObject());
            else filtered.accept(id, origin);
        } catch (RuntimeException error) {
            throw new IOException("Invalid " + directory + " " + origin + ": " + error.getMessage(), error);
        }
    }

    public Map<String,String> report() {
        var result = new LinkedHashMap<String,String>();
        stacks.values().forEach(files -> files.forEach(file -> result.put(file.origin(),
                file.decision + " " + file.digest())));
        return Collections.unmodifiableMap(result);
    }

    public static HighwayResourceManager remote(com.google.gson.JsonObject json) throws IOException {
        var resources = new HighwayResourceManager(false);
        var priorities = new JsonObject();
        priorities.add("entries", json.getAsJsonObject("recipe_priorities"));
        resources.add("server", "neoforge/recipe_priorities.json", priorities.toString().getBytes(StandardCharsets.UTF_8));
        for (String directory : List.of("recipe", "advancement")) {
            json.getAsJsonObject(directory).entrySet().forEach(entry -> {
                var id = Identifier.parse(entry.getKey());
                var path = id.withPath(directory + "/" + id.getPath() + ".json");
                resources.stacks.put(path, List.of(new FileResource(resources.sources.get("server"), path, 0,
                        entry.getValue().toString().getBytes(StandardCharsets.UTF_8))));
            });
        }
        return resources;
    }

    public static HighwayResourceManager discover(Path save) throws IOException {
        var sources = new ArrayList<Source>();
        ModEvents.broadcast(() -> new AddPackFindersEvent(sources::add));
        return read(FishLoader.dataRoots(), sources, save, dedicated());
    }

    public static HighwayResourceManager read(Map<String,List<Path>> roots, List<Source> sources, Path save) throws IOException {
        return read(roots, sources, save, false);
    }

    private static boolean dedicated() {
        return org.moddedmite.fishloader.api.Loader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER;
    }

    private static HighwayResourceManager read(Map<String,List<Path>> roots, List<Source> sources, Path save, boolean languages) throws IOException {
        var index = new HighwayResourceManager(languages);
        index.defaults();
        for (var source : sources) if (source.position() == Position.BOTTOM) index.extra(source);
        for (var mod : roots.entrySet()) {
            index.claim(mod.getKey());
            for (var root : mod.getValue()) index.mod(mod.getKey(), root);
        }
        for (var source : sources) if (source.position() == Position.TOP) index.extra(source);
        if (save != null) index.save(save);
        return index;
    }

    private void extra(Source source) throws IOException {
        pack(source.id().toString(), source.root());
    }

    private void claim(String id) throws IOException {
        sources.computeIfAbsent(id, IndexedPack::new);
        if (!packs.add(id)) throw new IOException("Duplicate data pack " + id);
    }

    private static void rejectLink(Path path) throws IOException {
        if (Files.isSymbolicLink(path)) throw new IOException("Linked data pack path " + path);
    }

    private void save(Path save) throws IOException {
        Path folder = save.resolve("datapacks"), config = save.resolve("fish-datapacks.json");
        rejectLink(folder);
        rejectLink(config);
        if (Files.exists(config)) {
            if (!Files.isRegularFile(config)) throw new IOException("Invalid fish-datapacks.json");
            try (var reader = new JsonReader(new InputStreamReader(new ByteArrayInputStream(
                    bounded(config, 1 << 20)), StandardCharsets.UTF_8.newDecoder()))) {
                var json = DataFiles.readObject(reader);
                if (json.size() != 1 || !json.has("enabled")) throw new IOException("Expected enabled list");
                for (var entry : json.getAsJsonArray("enabled")) {
                    if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString())
                        throw new IOException("Expected pack name");
                    String name = entry.getAsString();
                    if (name.contains(":") || name.isBlank() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\"))
                        throw new IOException("Invalid pack name " + name);
                    pack("file/" + name, folder.resolve(name));
                }
            } catch (IOException | RuntimeException ex) {
                throw new IOException("Invalid fish-datapacks.json: " + ex.getMessage(), ex);
            }
        } else if (Files.exists(folder)) {
            try (var children = Files.list(folder)) {
                var sorted = children.limit(ENTRY_LIMIT + 1).sorted().toList();
                if (sorted.size() > ENTRY_LIMIT) throw new IOException("Too many entries in datapacks/");
                for (var child : sorted) {
                    rejectLink(child);
                    String name = child.getFileName().toString();
                    if (name.endsWith(".zip") || Files.isDirectory(child.resolve("data")))
                        pack("file/" + name, child);
                }
            }
        }
    }

    private void mod(String id, Path data) throws IOException {
        sources.computeIfAbsent(id, IndexedPack::new);
        selection.add(new Root(id, data, true));
        directory(id, data);
    }

    private void pack(String id, Path root) throws IOException {
        selection.add(new Root(id, root, false));
        claim(id);
        rejectLink(root);
        if (Files.isDirectory(root)) directory(id, root.resolve("data"));
        else if (Files.isRegularFile(root) && root.toString().endsWith(".zip")) zip(id, root);
        else throw new IOException("Missing or invalid data pack " + id);
    }

    private void count(String pack) throws IOException {
        if (++entries > ENTRY_LIMIT) throw new IOException("Too many data pack entries at " + pack);
    }

    private void directory(String pack, Path root) throws IOException {
        rejectLink(root);
        if (!Files.isDirectory(root)) throw new IOException("Missing data/ for " + pack);
        priority++;
        if (serverLanguages) readLanguages(pack, root.resolveSibling("assets"));
        try (var paths = Files.walk(root)) {
            var it = paths.iterator();
            while (it.hasNext()) {
                Path file = it.next();
                count(pack);
                rejectLink(file);
                if (!file.toString().endsWith(".json") || !Files.isRegularFile(file)) continue;
                String name = root.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
                if (name.contains("/")) add(pack, name, bounded(file, FILE_LIMIT));
            }
        } catch (UncheckedIOException ex) {
            throw ex.getCause();
        }
    }

    // Capture only the dedicated server's default locale, never the entire assets tree.
    private void readLanguages(String pack, Path assets) throws IOException {
        var metadata = assets.resolveSibling(PackResources.PACK_META);
        if (Files.isRegularFile(metadata, LinkOption.NOFOLLOW_LINKS)) {
            languageResource(pack, PackResources.PACK_META, () -> Files.newInputStream(metadata));
        }
        if (!Files.isDirectory(assets, LinkOption.NOFOLLOW_LINKS)) return;
        try (var namespaces = Files.newDirectoryStream(assets)) {
            for (var namespace : namespaces) {
                var name = namespace.getFileName().toString();
                if (!FileUtil.isValidPathSegment(name) || !Files.isDirectory(namespace, LinkOption.NOFOLLOW_LINKS)) continue;
                var directory = namespace.resolve("lang");
                if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) continue;
                var file = directory.resolve("en_us.json");
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    languageResource(pack, "assets/" + name + "/lang/en_us.json", () -> Files.newInputStream(file));
            }
        }
    }

    private void languageResource(String pack, String path, IoSupplier<InputStream> source) throws IOException {
        boolean metadata = path.equals(PackResources.PACK_META);
        Identifier id = null;
        if (!metadata) {
            if (!path.startsWith("assets/") || !path.endsWith("/lang/en_us.json")) return;
            String[] parts = path.split("/");
            if (parts.length != 4 || !FileUtil.isValidPathSegment(parts[1])) return;
            id = Identifier.fromNamespaceAndPath(parts[1], "lang/en_us.json");
        }
        int limit = Math.min(metadata ? 1 << 20 : FILE_LIMIT, TOTAL_LIMIT - languageBytes);
        try (var input = source.get()) {
            var data = input.readNBytes(limit + 1);
            if (data.length > limit) throw new IOException("Language resource byte limit exceeded at " + pack + " " + path);
            languageBytes += data.length;
            if (metadata) sources.get(pack).metadata = data;
            else sources.get(pack).languages.put(id, data);
        }
    }

    private static byte[] bounded(Path file, int limit) throws IOException {
        try (var input = Files.newInputStream(file)) {
            var data = input.readNBytes(limit + 1);
            if (data.length > limit) throw new IOException("Oversized resource " + file);
            return data;
        }
    }

    private void zip(String pack, Path root) throws IOException {
        priority++;
        try (var zip = new ZipFile(root.toFile())) {
            var names = new HashSet<String>();
            boolean found = false;
            for (var it = zip.entries(); it.hasMoreElements();) {
                var entry = it.nextElement();
                count(pack);
                String name = entry.getName();
                if (!names.add(name)) throw new IOException("Duplicate ZIP entry " + name);
                if (name.startsWith("/") || name.contains("\\") || name.contains(":") || name.contains("//")
                        || Arrays.stream(name.split("/")).anyMatch(p -> p.equals("..") || p.equals(".")))
                    throw new IOException("Invalid ZIP path " + name);
                if (serverLanguages && !entry.isDirectory() && (name.equals(PackResources.PACK_META) || name.startsWith("assets/")))
                    languageResource(pack, name, () -> zip.getInputStream(entry));
                if (!name.startsWith("data/")) continue;
                found = true;
                if (entry.isDirectory() || !name.endsWith(".json")) continue;
                try (var input = zip.getInputStream(entry)) {
                    add(pack, name.substring(5), input.readNBytes(FILE_LIMIT + 1));
                }
            }
            if (!found) throw new IOException("Missing data/");
        } catch (IOException ex) {
            throw new IOException("Invalid pack " + pack + ": " + ex.getMessage(), ex);
        }
    }

    private void add(String pack, String name, byte[] data) throws IOException {
        int slash = name.indexOf('/');
        var id = slash <= 0 ? null : Identifier.tryBuild(name.substring(0, slash), name.substring(slash + 1));
        if (id == null || FileUtil.decomposePath(name).isError()
                || id.getPath().endsWith("/.json") || id.getPath().equals(".json"))
            throw new IOException("Invalid resource " + pack + " " + name);
        if (data.length > FILE_LIMIT || (bytes += data.length) > TOTAL_LIMIT)
            throw new IOException("Resource byte limit exceeded at " + pack + " " + name);
        stacks.computeIfAbsent(id, ignored -> new ArrayList<>()).add(new FileResource(sources.computeIfAbsent(pack, IndexedPack::new), id, priority, data));
    }
}
