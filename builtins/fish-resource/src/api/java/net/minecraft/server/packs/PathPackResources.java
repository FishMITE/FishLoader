package net.minecraft.server.packs;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.FileUtil;

public class PathPackResources extends AbstractPackMetadataResources implements PackResources {
    private static final System.Logger LOGGER = System.getLogger(PathPackResources.class.getName());
    private static final boolean DEVELOPMENT = Boolean.getBoolean("fabric.development");
    private final Path root;

    public PathPackResources(String packId, Optional<KnownPack> knownPackInfo, Path root) {
        super(packId, knownPackInfo);
        this.root = root;
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        FileUtil.validatePath(path);
        Path pathInRoot = FileUtil.resolvePath(this.root, List.of(path));
        return Files.exists(pathInRoot) ? IoSupplier.create(pathInRoot) : null;
    }

    public static boolean validatePath(Path path) {
        if (!net.minecraft.SharedConstants.DEBUG_VALIDATE_RESOURCE_PATH_CASE) {
            return true;
        }

        if (path.getFileSystem() != FileSystems.getDefault()) {
            return true;
        }

        try {
            return path.toRealPath().endsWith(path);
        } catch (IOException e) {
            LOGGER.log(System.Logger.Level.WARNING, "Failed to resolve real path for " + path, e);
            return false;
        }
    }

    private Path topPackDir(PackType type) {
        return this.root.resolve(type.getDirectory());
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
        Path topDir = this.topPackDir(type);
        return getResource(topDir, location);
    }

    public static IoSupplier<InputStream> getResource(Path topDir, Identifier location) {
        if (!FileUtil.isValidPathSegment(location.getNamespace())) return null;
        Path namespaceDir = topDir.resolve(location.getNamespace());
        return FileUtil.decomposePath(location.getPath()).mapOrElse(decomposedPath -> {
            Path resolvedPath = FileUtil.resolvePath(namespaceDir, decomposedPath);
            return returnFileIfExists(resolvedPath);
        }, error -> {
            LOGGER.log(System.Logger.Level.ERROR, "Invalid path {0}: {1}", location, error.message());
            return null;
        });
    }

    private static IoSupplier<InputStream> returnFileIfExists(Path resolvedPath) {
        return Files.exists(resolvedPath) && validatePath(resolvedPath) ? IoSupplier.create(resolvedPath) : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String directory, PackResources.ResourceOutput output) {
        Path topDir = this.topPackDir(type);
        listResources(topDir, namespace, directory, output);
    }

    public static void listResources(Path topPath, String namespace, String directory, PackResources.ResourceOutput output) {
        if (!FileUtil.isValidPathSegment(namespace)) return;
        (directory.isEmpty() ? com.mojang.serialization.DataResult.success(List.<String>of()) : FileUtil.decomposePath(directory)).ifSuccess(decomposedPath -> {
            Path namespaceDir = topPath.resolve(namespace);
            listPath(namespace, namespaceDir, decomposedPath, output);
        }).ifError(error -> LOGGER.log(System.Logger.Level.ERROR, "Invalid path {0}: {1}", directory, error.message()));
    }

    public static void listPath(String namespace, Path topDir, List<String> decomposedPrefixPath, PackResources.ResourceOutput output) {
        if (!decomposedPrefixPath.isEmpty()) FileUtil.validatePath(decomposedPrefixPath.toArray(String[]::new));
        Path targetPath = FileUtil.resolvePath(topDir, decomposedPrefixPath);

        try (Stream<Path> files = Files.find(targetPath, Integer.MAX_VALUE, PathPackResources::isRegularFile)) {
            files.forEach(file -> {
                String resourcePath = topDir.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
                Identifier identifier = Identifier.tryBuild(namespace, resourcePath);
                if (identifier == null) {
                    LOGGER.log(System.Logger.Level.ERROR, "Invalid path in pack: {0}:{1}, ignoring", namespace, resourcePath);
                } else {
                    output.accept(identifier, IoSupplier.create(file));
                }
            });
        } catch (NoSuchFileException | NotDirectoryException var10) {
        } catch (IOException e) {
            LOGGER.log(System.Logger.Level.ERROR, "Failed to list path " + targetPath, e);
        }
    }

    private static boolean isRegularFile(Path file, BasicFileAttributes attributes) {
        return !DEVELOPMENT
            ? attributes.isRegularFile()
            : attributes.isRegularFile() && !".ds_store".equalsIgnoreCase(file.getFileName().toString());
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Path assetRoot = this.topPackDir(type);
        return getNamespaces(assetRoot);
    }

    public static Set<String> getNamespaces(Path rootDir) {
        Set<String> namespaces = new HashSet<>();

        try (DirectoryStream<Path> directDirs = Files.newDirectoryStream(rootDir)) {
            for (Path directDir : directDirs) {
                if (!Files.isDirectory(directDir)) {
                    LOGGER.log(System.Logger.Level.WARNING, "Non-directory entry {0} found in namespace directory, rejecting", directDir);
                } else {
                    String namespace = directDir.getFileName().toString();
                    if (Identifier.isValidNamespace(namespace)) {
                        namespaces.add(namespace);
                    } else {
                        LOGGER.log(System.Logger.Level.WARNING, "Non {0} character in namespace {1} in pack directory {2}, ignoring", "[a-z0-9_.-]", namespace, rootDir);
                    }
                }
            }
        } catch (NoSuchFileException | NotDirectoryException var8) {
        } catch (IOException e) {
            LOGGER.log(System.Logger.Level.ERROR, "Failed to list path " + rootDir, e);
        }

        return namespaces;
    }

    @Override
    public void close() {
    }
}
