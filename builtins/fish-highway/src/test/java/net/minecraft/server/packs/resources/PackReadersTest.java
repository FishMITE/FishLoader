package net.minecraft.server.packs.resources;

import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.repository.KnownPack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static net.minecraft.server.packs.PackType.*;
import static org.junit.jupiter.api.Assertions.*;

class PackReadersTest {
    private static final Optional<KnownPack> KNOWN = Optional.of(new KnownPack("test", "example", "1"));
    private static final Identifier KEY = Identifier.parse("example:dir/nested/value.json");
    private static final MetadataSectionType<String> LABEL = new MetadataSectionType<>("label", Codec.STRING);
    private static final Map<String, String> FILES = Map.of(
            "pack.mcmeta", """
                {"label":"root","overlays":{"entries":[{"directory":"first","min_format":129,"max_format":129}]},
                 "neoforge:overlays":{"entries":[{"directory":"last","min_format":129,"max_format":129}]},
                 "filter":{"block":[{"namespace":"example","path":"dir/hidden"}]}}
                """,
            "data/example/dir/nested/value.json", "base",
            "assets/client/dir/sound.ogg", "audio",
            "first/data/example/dir/nested/value.json", "first",
            "first/data/extra/dir/item.json", "extra",
            "last/data/example/dir/nested/value.json", "last",
            "last/data/example/dir/nested/value.json.mcmeta", "{\"label\":\"sidecar\"}",
            "last/pack.mcmeta", "{\"label\":\"wrong\"}");

    private static void archive(Path file) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            // Real mod jars can omit all directory entries.
            for (var entry : FILES.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
    }

    private static void verify(Function<String, PackResources> open, Path lower) throws IOException {
        var primary = open.apply("");
        var version = PackFormat.of(129);
        var vanilla = primary.getMetadataSection(OverlayMetadataSection.SERVER_TYPE).overlaysForVersion(version);
        var neo = primary.getMetadataSection(OverlayMetadataSection.NEOFORGE_SERVER_TYPE).overlaysForVersion(version);
        assertEquals(List.of("first"), vanilla);
        assertEquals(List.of("last"), neo);
        var overlays = java.util.stream.Stream.concat(vanilla.stream(), neo.stream()).map(open).toList();
        var pack = new OverlayedPackResources(primary, overlays);
        try (var manager = new MultiPackResourceManager(SERVER_DATA,
                List.of(new PathPackResources("lower", Optional.empty(), lower), pack))) {
            assertEquals("root", pack.getMetadataSection(LABEL));
            assertEquals(Set.of("example", "extra"), manager.getNamespaces());
            assertEquals(Set.of("client"), pack.getNamespaces(CLIENT_RESOURCES));
            assertNull(pack.getResource(CLIENT_RESOURCES, KEY));
            try (var audio = pack.getResource(CLIENT_RESOURCES, Identifier.parse("client:dir/sound.ogg")).get()) {
                assertEquals("audio", new String(audio.readAllBytes(), StandardCharsets.UTF_8));
            }
            var resource = manager.getResourceOrThrow(KEY);
            assertEquals("mod/example", resource.sourcePackId());
            assertEquals(KNOWN, resource.knownPackInfo());
            assertEquals("last", resource.readAllAsString());
            assertEquals("sidecar", resource.metadata().getSection(LABEL).orElseThrow());
            var files = manager.listResources("dir", id -> true);
            var extra = Identifier.parse("extra:dir/item.json");
            assertEquals(Set.of(KEY, extra), files.keySet());
            assertEquals("last", files.get(KEY).readAllAsString());
            assertEquals("extra", files.get(extra).readAllAsString());
            assertEquals(1, manager.getResourceStack(KEY).size());
            assertEquals(1, manager.listResourceStacks("dir", KEY::equals).get(KEY).size());
            assertTrue(manager.getResource(Identifier.parse("example:dir/hidden")).isEmpty());
        }
    }

    @Test void directoryZipAndMountedJar(@TempDir Path dir) throws IOException {
        var lower = dir.resolve("lower");
        Files.writeString(Files.createDirectories(lower.resolve("data/example/dir")).resolve("hidden"), "filtered");
        var root = dir.resolve("pack");
        for (var entry : FILES.entrySet()) {
            var file = root.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
        }
        verify(prefix -> new PathPackResources("mod/example", KNOWN, root.resolve(prefix)), lower);
        var jar = dir.resolve("pack.jar");
        var access = new FilePackResources.SharedZipFileAccess(jar.toFile());
        archive(jar);
        verify(prefix -> new FilePackResources("mod/example", KNOWN, access, prefix), lower);
        try (var fs = FileSystems.newFileSystem(jar)) {
            verify(prefix -> new PathPackResources("mod/example", KNOWN, fs.getPath("/").resolve(prefix)), lower);
            assertTrue(fs.isOpen());
            assertTrue(Files.exists(fs.getPath("/pack.mcmeta")));
        }
    }

    @Test void cachedMetadataAndInvalidPaths(@TempDir Path dir) throws IOException {
        var file = dir.resolve("pack.mcmeta");
        try (var pack = new PathPackResources("a", Optional.empty(), dir)) {
            assertNull(pack.getMetadataSection(LABEL));
            Files.writeString(file, "{\"label\":\"first\"}");
            assertNull(pack.getMetadataSection(LABEL));
            assertThrows(IllegalArgumentException.class, () -> pack.getRootResource("..", "pack.mcmeta"));
            assertNull(pack.getResource(SERVER_DATA, Identifier.parse("example:../pack.mcmeta")));
            assertNull(pack.getResource(SERVER_DATA, Identifier.parse("..:pack.mcmeta")));
        }
        try (var pack = new PathPackResources("b", Optional.empty(), dir)) {
            assertEquals("first", pack.getMetadataSection(LABEL));
            Files.writeString(file, "{");
            assertEquals("first", pack.getMetadataSection(LABEL));
        }
        try (var pack = new PathPackResources("c", Optional.empty(), dir)) {
            assertThrows(JsonParseException.class, () -> pack.getMetadataSection(LABEL));
        }
    }

    @Test void failedZipIsNotRetriedAndCloseReleasesEntries(@TempDir Path dir) throws IOException {
        var jar = Files.writeString(dir.resolve("bad.zip"), "broken");
        try (var failed = new FilePackResources("broken", KNOWN, new FilePackResources.SharedZipFileAccess(jar.toFile()), "")) {
            assertTrue(failed.getNamespaces(SERVER_DATA).isEmpty());
            archive(jar);
            assertNull(failed.getRootResource("pack.mcmeta"));
        }
        var access = new FilePackResources.SharedZipFileAccess(jar.toFile());
        var pack = new FilePackResources("working", KNOWN, access, "");
        var entry = pack.getResource(SERVER_DATA, KEY);
        pack.close();
        pack.close();
        assertThrows(IllegalStateException.class, entry::get);
        Files.move(jar, dir.resolve("old.zip"));
        archive(jar);
        try (access) {
            assertEquals("root", pack.getMetadataSection(LABEL));
        }
    }
}
