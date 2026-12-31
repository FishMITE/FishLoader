package org.moddedmite.fishloader.builtin.highway.game.resources;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.OverworldBiomes;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FileUtil;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import net.xiaoyu233.fml.ModResourceManager;
import org.moddedmite.fishloader.api.event.ModEvents;

/** Bounded pack snapshots and the shared server view for one reload attempt. */
public final class HighwayResourceManager implements ResourceManager {
    private final boolean serverLanguages;
    private int auxiliaryBytes;
    private HighwayResourceManager(boolean serverLanguages) {
        this.serverLanguages = serverLanguages;
    }

    public static HighwayResourceManager worldgenTags(Map<Identifier, List<String>> stacks) throws IOException {
        var manager = new HighwayResourceManager(false);
        for (var stack : stacks.entrySet()) {
            var id = stack.getKey();
            int priority = 0;
            for (var json : stack.getValue()) {
                String pack = "worldgen/" + priority++;
                manager.count(pack);
                manager.add(pack, id.getNamespace() + "/" + id.getPath(), json.getBytes(StandardCharsets.UTF_8));
            }
        }
        return manager.finish();
    }

    private static final int FILE_LIMIT = 8 << 20, TOTAL_LIMIT = 128 << 20;
    static final int ENTRY_LIMIT = 100_000;

    private final Map<String, IndexedPack> sources = new LinkedHashMap<>();

    private static final class IndexedPack extends AbstractPackMetadataResources implements PackResources {
        private final Map<String, NavigableMap<String, byte[]>> languages = new TreeMap<>();
        private final Map<String, NavigableMap<String, byte[]>> files = new TreeMap<>();
        private byte[] metadata;

        IndexedPack(String name) { super(name, Optional.empty()); }
        IndexedPack(PackResources layer) { super(layer.packId(), layer.knownPackInfo()); }
        public void close() {} // Snapshots own byte arrays, not open files.

        public IoSupplier<InputStream> getRootResource(String... path) {
            return metadata != null && path.length == 1 && PACK_META.equals(path[0])
                    ? () -> new ByteArrayInputStream(metadata) : null;
        }

        private Map<String, NavigableMap<String, byte[]>> entries(PackType type) {
            return type == PackType.SERVER_DATA ? files : languages;
        }

        void put(PackType type, Identifier id, byte[] bytes) throws IOException {
            var paths = entries(type).computeIfAbsent(id.getNamespace(), ignored -> new TreeMap<>());
            if (paths.putIfAbsent(id.getPath(), bytes) != null)
                throw new IOException("Duplicate resource " + packId() + " " + id);
        }

        public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
            var paths = entries(type).get(id.getNamespace());
            var bytes = paths == null ? null : paths.get(id.getPath());
            return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
        }

        public Set<String> getNamespaces(PackType type) {
            return Collections.unmodifiableSet(entries(type).keySet());
        }

        public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
            var paths = entries(type).get(namespace);
            if (paths == null) return;
            String prefix = directory.isEmpty() ? "" : directory + "/";
            for (var entry : paths.tailMap(prefix, true).entrySet()) {
                if (!entry.getKey().startsWith(prefix)) break;
                var bytes = entry.getValue();
                output.accept(Identifier.fromNamespaceAndPath(namespace, entry.getKey()), () -> new ByteArrayInputStream(bytes));
            }
        }
    }

    @Override public Set<String> getNamespaces() { return Collections.unmodifiableSet(manager.getNamespaces()); }
    @Override public java.util.stream.Stream<PackResources> listPacks() { return manager.listPacks(); }

    // Keep the selected descriptors, never the JSON buffers or open archives, between reloads.
    public record Root(Pack descriptor, List<Path> modRoots) {
        public Root { modRoots = List.copyOf(modRoots); }
        public String pack() { return descriptor.getId(); }
    }
    private final List<Root> selection = new ArrayList<>();
    public List<Root> selection() { return List.copyOf(selection); }

    // Stable R196 projections, also the lowest-priority is_overworld definition.
    public static final List<String> OVERWORLD_BIOMES = List.of(("ocean plains desert windswept_hills forest taiga swamp river frozen_ocean frozen_river " +
                "snowy_plains ice_mountains beach desert_hills forest_hills taiga_hills extreme_hills_edge " +
                "jungle jungle_hills mite:desert_river mite:jungle_river mite:swamp_river").split(" "));

    private void defaults() throws IOException {
        var biomes = new com.google.gson.JsonArray();
        var names = new ArrayList<>(OVERWORLD_BIOMES);
        OverworldBiomes.registered().keySet().forEach(id -> names.add(id.toString()));
        for (var name : names) {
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
        for (var root : selection) index.capture(root);
        return index.finish();
    }

    private int entries, bytes;
    private MultiPackResourceManager manager;

    private DataFiles data;
    public DataFiles data() { return data; }

    private HighwayResourceManager finish() {
        manager = new MultiPackResourceManager(PackType.SERVER_DATA, List.copyOf(sources.values()));
        var mods = new HashSet<String>();
        for (var root : selection) if (!root.modRoots.isEmpty()) mods.add(root.pack());
        data = new DataFiles(manager, mods, !selection.isEmpty());
        return this;
    }

    @Override public List<Resource> getResourceStack(Identifier id) {
        return manager.getResourceStack(id);
    }

    @Override public Optional<Resource> getResource(Identifier id) {
        return manager.getResource(id);
    }

    @Override public Map<Identifier, Resource> listResources(String directory, Selector filter) {
        return manager.listResources(directory, filter);
    }

    @Override public Map<Identifier, List<Resource>> listResourceStacks(String directory, Selector filter) {
        return manager.listResourceStacks(directory, filter);
    }

    public static HighwayResourceManager remote(com.google.gson.JsonObject json) throws IOException {
        var resources = new HighwayResourceManager(false);
        var priorities = new JsonObject();
        priorities.add("entries", json.getAsJsonObject("recipe_priorities"));
        resources.add("server", "neoforge/recipe_priorities.json", priorities.toString().getBytes(StandardCharsets.UTF_8));
        for (String directory : List.of("recipe", "advancement")) {
            var converter = net.minecraft.resources.FileToIdConverter.json(directory);
            for (var entry : json.getAsJsonObject(directory).entrySet()) {
                var path = converter.idToFile(Identifier.parse(entry.getKey()));
                resources.count("server");
                resources.add("server", path.getNamespace() + "/" + path.getPath(),
                        entry.getValue().toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        return resources.finish();
    }

    public static HighwayResourceManager discover(Path save) throws IOException {
        var finders = new ArrayList<RepositorySource>();
        ModEvents.broadcast(() -> new AddPackFindersEvent(PackType.SERVER_DATA, finders::add, false));
        boolean dedicated = org.moddedmite.fishloader.api.Loader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER;
        return read(ModResourceManager.packRoots(), finders, save, dedicated);
    }

    public static HighwayResourceManager read(Map<String,List<Path>> roots, List<RepositorySource> finders, Path save) throws IOException {
        return read(roots, finders, save, false);
    }

    private static HighwayResourceManager read(Map<String,List<Path>> roots, List<RepositorySource> finders,
                                                Path save, boolean languages) throws IOException {
        net.minecraft.SharedConstants.tryDetectVersion();
        var index = new HighwayResourceManager(languages);
        index.defaults();
        var files = new SavePackSource(save);
        for (var entry : roots.entrySet()) {
            if (!entry.getKey().equals("minecraft"))
                for (var root : entry.getValue()) SavePackSource.validateMetadata(root);
        }
        var repository = new PackRepository(ResourcePackLoader.buildPackFinder(roots, PackType.SERVER_DATA));
        for (var finder : finders) repository.addPackFinder(finder);
        repository.addPackFinder(files);
        var selected = new ArrayList<String>();
        selected.add(ResourcePackLoader.MOD_DATA_ID);
        selected.addAll(files.selectedIds());
        try {
            repository.reload();
            repository.setSelected(selected);
            var mods = Set.copyOf(repository.getPack(ResourcePackLoader.MOD_DATA_ID).getChildren());
            for (var pack : repository.getSelectedPacks()) {
                var paths = mods.contains(pack) ? roots.get(pack.getId().substring("mod/".length())) : List.<Path>of();
                index.capture(new Root(pack, paths));
            }
        } catch (UncheckedIOException error) {
            throw error.getCause();
        }
        return index.finish();
    }

    private void capture(Root root) throws IOException {
        selection.add(root);
        for (var path : root.modRoots) SavePackSource.validateRoot(path);
        try (var opened = root.descriptor.open()) {
            var layers = opened.iterator();
            while (layers.hasNext()) {
                try (var layer = layers.next()) {
                    String name = layer.packId();
                    var snapshot = new IndexedPack(layer);
                    if (sources.putIfAbsent(name, snapshot) != null) throw new IOException("Duplicate data pack " + name);
                    var metadata = layer.getRootResource(PackResources.PACK_META);
                    if (metadata != null) snapshot.metadata = auxiliary(name, metadata, 1 << 20);
                    for (var namespace : layer.getNamespaces(PackType.SERVER_DATA)) {
                        layer.listResources(PackType.SERVER_DATA, namespace, "", (id, supplier) -> {
                            try (var input = supplier.get()) {
                                count(name);
                                add(name, id.getNamespace() + "/" + id.getPath(), input.readNBytes(FILE_LIMIT + 1));
                            } catch (IOException error) {
                                throw new UncheckedIOException(error);
                            }
                        });
                    }
                    if (serverLanguages) for (var namespace : layer.getNamespaces(PackType.CLIENT_RESOURCES)) {
                        var id = Identifier.fromNamespaceAndPath(namespace, "lang/en_us.json");
                        var locale = layer.getResource(PackType.CLIENT_RESOURCES, id);
                        if (locale != null) snapshot.put(PackType.CLIENT_RESOURCES, id, auxiliary(name, locale, FILE_LIMIT));
                    }
                }
            }
        } catch (UncheckedIOException error) {
            throw error.getCause();
        }
    }

    private void count(String pack) throws IOException {
        if (++entries > ENTRY_LIMIT) throw new IOException("Too many data pack entries at " + pack);
    }

    private byte[] auxiliary(String pack, IoSupplier<InputStream> source, int fileLimit) throws IOException {
        int limit = Math.min(fileLimit, TOTAL_LIMIT - auxiliaryBytes);
        try (var input = source.get()) {
            var data = input.readNBytes(limit + 1);
            if (data.length > limit) throw new IOException("Metadata or locale byte limit exceeded at " + pack);
            auxiliaryBytes += data.length;
            return data;
        }
    }

    static Identifier validateName(String name) throws IOException {
        int slash = name.indexOf('/');
        var id = slash <= 0 ? null : Identifier.tryBuild(name.substring(0, slash), name.substring(slash + 1));
        if (id == null || FileUtil.decomposePath(name).isError()
                || id.getPath().endsWith("/.json") || id.getPath().equals(".json")) {
            throw new IOException("Invalid resource " + name);
        }
        return id;
    }

    private void add(String pack, String name, byte[] data) throws IOException {
        var id = validateName(name);
        if (data.length > FILE_LIMIT || (bytes += data.length) > TOTAL_LIMIT)
            throw new IOException("Resource byte limit exceeded at " + pack + " " + name);
        sources.computeIfAbsent(pack, IndexedPack::new).put(PackType.SERVER_DATA, id, data);
    }
}
