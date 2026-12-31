package net.neoforged.neoforge.resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ResourcePackLoaderTest {
    private static final PackType TYPE = PackType.SERVER_DATA;

    @Test void multipleRootsAreOnePackWithFirstRootPriority(@TempDir Path dir) throws IOException {
        var a = dir.resolve("a");
        var b = dir.resolve("b");
        Files.writeString(Files.createDirectories(a.resolve("assets/client/lang")).resolve("en_us.json"), "{}");
        Files.writeString(Files.createDirectories(a.resolve("data/example/tags")).resolve("same.json"), "a");
        Files.writeString(Files.createDirectories(b.resolve("data/example/tags")).resolve("same.json"), "b");
        Files.writeString(Files.createDirectories(b.resolve("extra/data/example/tags")).resolve("overlay.json"), "extra");
        Files.writeString(Files.createDirectories(a.resolve("neo/data/example/tags")).resolve("overlay.json"), "neo");
        Files.writeString(b.resolve("pack.mcmeta"), """
                {"pack":{"description":{"translate":"example.pack"},"min_format":129,"max_format":129},
                 "overlays":{"entries":[{"directory":"extra","min_format":129,"max_format":129}]},
                 "neoforge:overlays":{"entries":[{"directory":"neo","min_format":[129,1],"max_format":129}]}}
                """);
        for (int minor : List.of(0, 1)) {
            var supplier = ResourcePackLoader.createPackForMod(List.of(a, b));
            var metadata = ResourcePackLoader.readPackMetadata("mod/test", supplier, TYPE, PackFormat.of(129, minor), false);
            var pack = supplier.openResources("mod/test", metadata).findFirst().orElseThrow();
            try (var manager = new MultiPackResourceManager(TYPE, List.of(pack))) {
                assertEquals(java.util.Set.of("example"), manager.getNamespaces());
                assertEquals(java.util.Set.of("client"), pack.getNamespaces(PackType.CLIENT_RESOURCES));
                var key = Identifier.parse("example:tags/same.json");
                assertEquals("a", manager.getResourceOrThrow(key).readAllAsString());
                assertEquals("a", manager.listResources("tags", key::equals).get(key).readAllAsString());
                assertEquals(1, manager.getResourceStack(key).size());
                assertEquals(minor == 0 ? "extra" : "neo",
                        manager.getResourceOrThrow(Identifier.parse("example:tags/overlay.json")).readAllAsString());
            }
        }
    }

    @Test void missingOrInvalidMetadataCannotExposeResources(@TempDir Path dir) throws IOException {
        var supplier = ResourcePackLoader.createPackForMod(List.of(dir));
        var version = PackFormat.of(129);
        assertThrows(IOException.class, () -> ResourcePackLoader.readPackMetadata("mod/test", supplier, TYPE, version, false));
        for (var json : List.of("{}", "{\"pack\":{}}", "{\"pack\":{\"description\":null}}",
                "{\"pack\":{\"description\":\"test\",\"min_format\":129,\"max_format\":129},\"features\":{\"enabled\":[\"test:unknown\"]}}")) {
            Files.writeString(dir.resolve("pack.mcmeta"), json);
            assertThrows(IOException.class, () -> ResourcePackLoader.readPackMetadata("mod/test", supplier, TYPE, version, false), json);
        }
        Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"valid fallback\"}}");
        var metadata = ResourcePackLoader.readPackMetadata("mod/test", supplier, TYPE, version, false);
        assertEquals(PackCompatibility.UNKNOWN, metadata.compatibility());
    }

    @Test void runtimeSourceGroupsModsInRegistrationOrderAndSharesBothTrees(@TempDir Path dir) throws IOException {
        net.minecraft.SharedConstants.tryDetectVersion();
        var first = dir.resolve("first");
        var second = dir.resolve("second");
        Files.writeString(Files.createDirectories(first.resolve("assets/demo/lang")).resolve("en_us.json"), "{}");
        Files.writeString(Files.createDirectories(second.resolve("data/demo/tags")).resolve("a.json"), "{}");
        Files.writeString(second.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"runtime\"}}");
        var roots = new java.util.LinkedHashMap<String, List<Path>>();
        roots.put("minecraft", List.of(dir));
        roots.put("z", List.of(first));
        roots.put("a", List.of(second));
        var repository = new PackRepository(ResourcePackLoader.buildPackFinder(roots, TYPE));
        repository.reload();
        assertEquals(List.of("mod_data"), List.copyOf(repository.getAvailableIds()));
        assertEquals(PackCompatibility.COMPATIBLE, repository.getPack("mod/a").getCompatibility());
        repository.setSelected(List.of("mod/a", "mod/z"));
        assertEquals(List.of("mod_data"), List.copyOf(repository.getSelectedIds()));
        try (var data = new MultiPackResourceManager(TYPE, repository.openAllSelected())) {
            assertEquals(List.of("mod_data", "mod/z", "mod/a"), data.listPacks().map(p -> p.packId()).toList());
            assertTrue(data.getResource(Identifier.parse("demo:tags/a.json")).isPresent());
            var assets = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, data.listPacks().toList());
            assertTrue(assets.getResource(Identifier.parse("demo:lang/en_us.json")).isPresent());
        }
    }
}
