package net.minecraft.server.packs;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.resources.IoSupplier;

public class FilePackResources extends AbstractPackMetadataResources implements PackResources {
    private static final System.Logger LOGGER = System.getLogger(FilePackResources.class.getName());
    private final FilePackResources.SharedZipFileAccess zipFileAccess;
    private final String prefix;

    public FilePackResources(String packId, Optional<KnownPack> knownPackInfo, FilePackResources.SharedZipFileAccess zipFileAccess, String prefix) {
        super(packId, knownPackInfo);
        this.zipFileAccess = zipFileAccess;
        this.prefix = prefix;
    }

    private static String getPathFromLocation(PackType type, Identifier location) {
        return String.format(Locale.ROOT, "%s/%s/%s", type.getDirectory(), location.getNamespace(), location.getPath());
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return this.getResource(String.join("/", path));
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
        return this.getResource(getPathFromLocation(type, location));
    }

    private String addPrefix(String path) {
        return this.prefix.isEmpty() ? path : this.prefix + "/" + path;
    }

    private IoSupplier<InputStream> getResource(String path) {
        ZipFile zipFile = this.zipFileAccess.getOrCreateZipFile();
        if (zipFile == null) {
            return null;
        }

        ZipEntry entry = zipFile.getEntry(this.addPrefix(path));
        return entry == null ? null : IoSupplier.create(zipFile, entry);
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        ZipFile zipFile = this.zipFileAccess.getOrCreateZipFile();
        if (zipFile == null) {
            return Set.of();
        }

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        Set<String> namespaces = new HashSet<>();
        String typePrefix = this.addPrefix(type.getDirectory() + "/");

        while (entries.hasMoreElements()) {
            ZipEntry zipEntry = entries.nextElement();
            String name = zipEntry.getName();
            String namespace = extractNamespace(typePrefix, name);
            if (!namespace.isEmpty()) {
                if (Identifier.isValidNamespace(namespace)) {
                    namespaces.add(namespace);
                } else {
                    LOGGER.log(System.Logger.Level.WARNING, "Non {0} character in namespace {1} in pack {2}, ignoring", "[a-z0-9_.-]", namespace, this.zipFileAccess.file);
                }
            }
        }

        return namespaces;
    }

    public static String extractNamespace(String prefix, String name) {
        if (!name.startsWith(prefix)) {
            return "";
        }

        int prefixLength = prefix.length();
        int firstPart = name.indexOf(47, prefixLength);
        return firstPart == -1 ? name.substring(prefixLength) : name.substring(prefixLength, firstPart);
    }

    @Override
    public void close() {
        this.zipFileAccess.close();
    }

    @Override
    public void listResources(PackType type, String namespace, String directory, PackResources.ResourceOutput output) {
        ZipFile zipFile = this.zipFileAccess.getOrCreateZipFile();
        if (zipFile != null) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            String root = this.addPrefix(type.getDirectory() + "/" + namespace + "/");
            String prefix = root + directory + "/";

            while (entries.hasMoreElements()) {
                ZipEntry zipEntry = entries.nextElement();
                if (!zipEntry.isDirectory()) {
                    String name = zipEntry.getName();
                    if (name.startsWith(prefix)) {
                        String path = name.substring(root.length());
                        Identifier id = Identifier.tryBuild(namespace, path);
                        if (id != null) {
                            output.accept(id, IoSupplier.create(zipFile, zipEntry));
                        } else {
                            LOGGER.log(System.Logger.Level.WARNING, "Invalid path in datapack: {0}:{1}, ignoring", namespace, path);
                        }
                    }
                }
            }
        }
    }

    public static class SharedZipFileAccess implements AutoCloseable {
        private final File file;
        private ZipFile zipFile;
        private boolean failedToLoad;

        public SharedZipFileAccess(File file) {
            this.file = file;
        }

        private ZipFile getOrCreateZipFile() {
            if (this.failedToLoad) {
                return null;
            }

            if (this.zipFile == null) {
                try {
                    this.zipFile = new ZipFile(this.file);
                } catch (IOException e) {
                    FilePackResources.LOGGER.log(System.Logger.Level.ERROR, "Failed to open pack " + this.file, e);
                    this.failedToLoad = true;
                    return null;
                }
            }

            return this.zipFile;
        }

        @Override
        public void close() {
            if (this.zipFile != null) {
                try {
                    this.zipFile.close();
                } catch (IOException ignored) {
                }
                this.zipFile = null;
            }
        }

        @Override
        @SuppressWarnings("removal")
        protected void finalize() throws Throwable {
            this.close();
            super.finalize();
        }
    }
}
