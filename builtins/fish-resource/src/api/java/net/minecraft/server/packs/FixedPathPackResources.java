package net.minecraft.server.packs;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.FileUtil;

public class FixedPathPackResources implements PackResources {
    private static final System.Logger LOGGER = System.getLogger(FixedPathPackResources.class.getName());
    private final String packId;
    private final Optional<KnownPack> knownPackInfo;
    private final ResourceMetadata builtInMetadata;
    private ResourceMetadata resourceMetadata;
    private final Map<PackType, Set<String>> namespaces;
    private final List<Path> rootPaths;
    private final Map<PackType, List<Path>> pathsForType;

    private FixedPathPackResources(
        String packId, Optional<KnownPack> knownPackInfo, ResourceMetadata metadata, Map<PackType, Set<String>> namespaces, List<Path> rootPaths, Map<PackType, List<Path>> pathsForType
    ) {
        this.packId = packId;
        this.knownPackInfo = knownPackInfo;
        this.builtInMetadata = metadata;
        this.namespaces = namespaces;
        this.rootPaths = rootPaths;
        this.pathsForType = pathsForType;
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        FileUtil.validatePath(path);
        List<String> pathList = List.of(path);

        for (Path rootPath : this.rootPaths) {
            Path pathInRoot = FileUtil.resolvePath(rootPath, pathList);
            if (Files.exists(pathInRoot) && PathPackResources.validatePath(pathInRoot)) {
                return IoSupplier.create(pathInRoot);
            }
        }

        return null;
    }

    public void listRawPaths(PackType type, Identifier resource, Consumer<Path> output) {
        if (!FileUtil.isValidPathSegment(resource.getNamespace())) return;
        FileUtil.decomposePath(resource.getPath()).ifSuccess(decomposedPath -> {
            String namespace = resource.getNamespace();

            for (Path typePath : this.pathsForType.get(type)) {
                Path namespacedPath = typePath.resolve(namespace);
                output.accept(FileUtil.resolvePath(namespacedPath, decomposedPath));
            }
        }).ifError(error -> LOGGER.log(System.Logger.Level.ERROR, "Invalid path {0}: {1}", resource, error.message()));
    }

    @Override
    public void listResources(PackType type, String namespace, String directory, PackResources.ResourceOutput output) {
        if (!FileUtil.isValidPathSegment(namespace)) return;
        (directory.isEmpty() ? com.mojang.serialization.DataResult.success(List.<String>of()) : FileUtil.decomposePath(directory)).ifSuccess(decomposedPath -> {
            List<Path> paths = this.pathsForType.get(type);
            int pathsSize = paths.size();
            if (pathsSize == 1) {
                getResources(output, namespace, paths.getFirst(), decomposedPath);
            } else if (pathsSize > 1) {
                Map<Identifier, IoSupplier<InputStream>> resources = new HashMap<>();

                for (int i = 0; i < pathsSize - 1; i++) {
                    getResources(resources::putIfAbsent, namespace, paths.get(i), decomposedPath);
                }

                Path lastPath = paths.getLast();
                if (resources.isEmpty()) {
                    getResources(output, namespace, lastPath, decomposedPath);
                } else {
                    getResources(resources::putIfAbsent, namespace, lastPath, decomposedPath);
                    resources.forEach(output);
                }
            }
        }).ifError(error -> LOGGER.log(System.Logger.Level.ERROR, "Invalid path {0}: {1}", directory, error.message()));
    }

    private static void getResources(PackResources.ResourceOutput result, String namespace, Path root, List<String> directory) {
        Path namespaceDir = root.resolve(namespace);
        PathPackResources.listPath(namespace, namespaceDir, directory, result);
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
        if (!FileUtil.isValidPathSegment(location.getNamespace())) return null;
        return FileUtil.decomposePath(location.getPath()).mapOrElse(decomposedPath -> {
            String namespace = location.getNamespace();

            for (Path typePath : this.pathsForType.get(type)) {
                Path resource = FileUtil.resolvePath(typePath.resolve(namespace), decomposedPath);
                if (Files.exists(resource) && PathPackResources.validatePath(resource)) {
                    return IoSupplier.create(resource);
                }
            }

            return null;
        }, error -> {
            LOGGER.log(System.Logger.Level.ERROR, "Invalid path {0}: {1}", location, error.message());
            return null;
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return this.namespaces.get(type);
    }

    @Override
    public <T> T getMetadataSection(MetadataSectionType<T> metadataSerializer) {
        try {
            if (this.resourceMetadata == null) {
                this.resourceMetadata = AbstractPackMetadataResources.loadMetadata(this);
            }

            Optional<T> section = this.resourceMetadata.getSection(metadataSerializer);
            if (section.isPresent()) {
                return section.get();
            }
        } catch (Exception e) {
            LOGGER.log(System.Logger.Level.WARNING, "Failed to parse pack metadata for " + this.packId, e);
        }

        return this.builtInMetadata.getSection(metadataSerializer).orElse(null);
    }

    @Override
    public String packId() {
        return this.packId;
    }

    @Override
    public Optional<KnownPack> knownPackInfo() {
        return this.knownPackInfo;
    }

    @Override
    public void close() {
    }

    public static class Builder {
        private final Set<Path> rootPaths = new LinkedHashSet<>();
        private final Map<PackType, Set<Path>> pathsForType = new EnumMap<>(PackType.class);
        private ResourceMetadata metadata = ResourceMetadata.EMPTY;
        private final Map<PackType, Set<String>> namespaces = new EnumMap<>(PackType.class);

        private static boolean validateDirPath(Path path) {
            if (!Files.exists(path)) {
                return false;
            } else if (!Files.isDirectory(path)) {
                throw new IllegalArgumentException("Path " + path.toAbsolutePath() + " is not directory");
            } else {
                return true;
            }
        }

        public void pushRootPath(Path path) {
            if (validateDirPath(path)) {
                this.rootPaths.add(path);
            }
        }

        public void pushPathForType(PackType packType, Path path) {
            if (validateDirPath(path)) {
                this.pathsForType.computeIfAbsent(packType, var0 -> new LinkedHashSet<>()).add(path);
            }
        }

        public void setMetadata(ResourceMetadata metadata) {
            this.metadata = metadata;
        }

        public void exposeNamespace(Collection<String> namespaces) {
            for (var type : PackType.values()) exposeNamespace(type, namespaces);
        }

        // A mounted Mod can span multiple classpath roots and supply different namespaces per tree.
        public void exposeNamespace(PackType type, Collection<String> namespaces) {
            this.namespaces.computeIfAbsent(type, ignored -> new HashSet<>()).addAll(namespaces);
        }

        public FixedPathPackResources build(String packId, Optional<KnownPack> knownPackInfo) {
            var paths = new EnumMap<PackType, List<Path>>(PackType.class);
            var exposed = new EnumMap<PackType, Set<String>>(PackType.class);
            for (var type : PackType.values()) {
                paths.put(type, copyAndReverse(this.pathsForType.getOrDefault(type, Set.of())));
                exposed.put(type, Set.copyOf(this.namespaces.getOrDefault(type, Set.of())));
            }
            return new FixedPathPackResources(
                packId, knownPackInfo,
                this.metadata,
                exposed,
                copyAndReverse(this.rootPaths),
                paths
            );
        }

        private static List<Path> copyAndReverse(Collection<Path> input) {
            List<Path> paths = new ArrayList<>(input);
            Collections.reverse(paths);
            return List.copyOf(paths);
        }
    }
}
