package net.neoforged.neoforge.resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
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
            var pack = ResourcePackLoader.createPackForMod("mod/test", List.of(a, b), TYPE, PackFormat.of(129, minor)).orElseThrow();
            try (var manager = new MultiPackResourceManager(TYPE, List.of(pack))) {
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
        var roots = List.of(dir);
        var version = PackFormat.of(129);
        assertTrue(ResourcePackLoader.createPackForMod("mod/test", roots, TYPE, version).isEmpty());
        for (var json : List.of("{}", "{\"pack\":{}}", "{\"pack\":{\"description\":null}}",
                "{\"pack\":{\"description\":\"test\",\"min_format\":129,\"max_format\":129},\"features\":{\"enabled\":[\"test:unknown\"]}}")) {
            Files.writeString(dir.resolve("pack.mcmeta"), json);
            assertTrue(ResourcePackLoader.createPackForMod("mod/test", roots, TYPE, version).isEmpty(), json);
        }
        Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"valid fallback\"}}");
        try (var pack = ResourcePackLoader.createPackForMod("mod/test", roots, TYPE, version).orElseThrow()) {
            assertEquals("mod/test", pack.packId());
        }
    }
}
