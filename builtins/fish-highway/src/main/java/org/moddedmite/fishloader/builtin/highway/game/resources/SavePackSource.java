package org.moddedmite.fishloader.builtin.highway.game.resources;

import com.google.gson.stream.JsonReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.RepositorySource;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import static org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager.ENTRY_LIMIT;

/** R196 stores enabled file names in fish-datapacks.json, lowest priority first. */
final class SavePackSource implements RepositorySource {
    private final Map<String, Path> files = new LinkedHashMap<>();

    SavePackSource(Path save) throws IOException {
        if (save != null) discover(save);
    }

    Set<String> selectedIds() { return Collections.unmodifiableSet(files.keySet()); }

    @Override public void loadPacks(Consumer<Pack> accept) {
        files.forEach((id, path) -> {
            try {
                accept.accept(ResourcePackLoader.readWithOptionalMeta(id, new Supplier(path), PackType.SERVER_DATA,
                        new PackSelectionConfig(false, Pack.Position.TOP, true)));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private record Supplier(Path path) implements Pack.ResourcesSupplier {
        public PackResources openMetadata(String id) {
            return open(id, List.of(), true);
        }

        public Stream<PackResources> openResources(String id, Pack.Metadata metadata) {
            return Stream.of(open(id, metadata.overlays(), false));
        }

        private PackResources open(String id, List<String> overlays, boolean metadataOnly) {
            try {
                rejectLink(path.getParent());
                rejectLink(path);
                FileSystem archive = null;
                if (!Files.isDirectory(path)) {
                    if (!Files.isRegularFile(path) || !path.toString().endsWith(".zip"))
                        throw new IOException("Missing or invalid data pack " + id);
                    validateZip(path);
                    archive = FileSystems.newFileSystem(path);
                }
                var owned = archive;
                Path root = owned == null ? path : owned.getPath("/");
                var primary = new PathPackResources(id, Optional.empty(), root) {
                    @Override public void close() {
                        if (owned != null) try { owned.close(); }
                        catch (IOException e) { throw new UncheckedIOException(e); }
                    }
                };
                try {
                    if (!Files.isDirectory(root.resolve("data"))) throw new IOException("Missing data/ for " + id);
                    if (metadataOnly) {
                        validateMetadata(root);
                        return primary;
                    }
                    validateRoot(root);
                    var layers = new ArrayList<PackResources>();
                    for (String name : overlays) {
                        if (name.equals(".") || name.equals("..") || !name.matches("[-_a-zA-Z0-9.]+"))
                            throw new IOException("Invalid overlay directory " + name);
                        var layer = root.resolve(name);
                        validateRoot(layer);
                        layers.add(new PathPackResources(id, Optional.empty(), layer));
                    }
                    return layers.isEmpty() ? primary : new OverlayedPackResources(primary, layers);
                } catch (IOException | RuntimeException e) {
                    primary.close();
                    throw e;
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Invalid pack " + id, e);
            }
        }
    }

    private static void validateZip(Path path) throws IOException {
        try (var zip = new ZipFile(path.toFile())) {
            if (zip.size() > ENTRY_LIMIT) throw new IOException("Too many entries in " + path);
            var names = new HashSet<String>();
            for (var it = zip.entries(); it.hasMoreElements();) {
                var name = it.nextElement().getName();
                if (!names.add(name)) throw new IOException("Duplicate ZIP entry " + name);
                if (name.startsWith("/") || name.contains("\\") || name.contains(":") || name.contains("//")
                        || Arrays.stream(name.split("/")).anyMatch(p -> p.equals("..") || p.equals(".")))
                    throw new IOException("Invalid ZIP path " + name);
            }
        }
    }

    static void validateMetadata(Path root) throws IOException {
        rejectLink(root);
        var meta = root.resolve(PackResources.PACK_META);
        rejectLink(meta);
        if (Files.exists(meta) && Files.size(meta) > (1 << 20)) throw new IOException("Oversized " + meta);
    }

    static void validateRoot(Path root) throws IOException {
        validateMetadata(root);
        var data = root.resolve("data");
        rejectLink(data);
        if (Files.isDirectory(data)) {
            try (var paths = Files.walk(data)) {
                var iterator = paths.iterator();
                int count = 0;
                while (iterator.hasNext()) {
                    var file = iterator.next();
                    if (++count > ENTRY_LIMIT) throw new IOException("Too many entries in " + data);
                    rejectLink(file);
                    if (file.toString().endsWith(".json") && Files.isRegularFile(file)) {
                        var name = data.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
                        if (name.contains("/")) HighwayResourceManager.validateName(name);
                    }
                }
            }
        }
        var assets = root.resolve("assets");
        rejectLink(assets);
        if (Files.isDirectory(assets)) try (var namespaces = Files.newDirectoryStream(assets)) {
            for (var namespace : namespaces) {
                rejectLink(namespace);
                rejectLink(namespace.resolve("lang"));
                rejectLink(namespace.resolve("lang/en_us.json"));
            }
        }
    }

    private static void rejectLink(Path path) throws IOException {
        if (Files.isSymbolicLink(path)) throw new IOException("Linked data pack path " + path);
    }

    private void discover(Path save) throws IOException {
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
                    if (files.put("file/" + name, folder.resolve(name)) != null) throw new IOException("Duplicate data pack " + name);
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
                        files.put("file/" + name, child);
                }
            }
        }
    }

    private static byte[] bounded(Path file, int limit) throws IOException {
        try (var input = Files.newInputStream(file)) {
            var data = input.readNBytes(limit + 1);
            if (data.length > limit) throw new IOException("Oversized resource " + file);
            return data;
        }
    }
}
