package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ResourcePackStoreTest {
    @TempDir Path root;

    @Test void preservesOrderEscapesAndExplicitEmptySelection() throws IOException {
        Path file = root.resolve("config/fish-resourcepacks.json");
        var names = List.of("base.zip", "雪\\\".zip", "override.zip");
        ResourcePackStore.write(file, names);
        assertEquals(names, ResourcePackStore.read(file));
        ResourcePackStore.write(file, List.of());
        assertEquals(List.of(), ResourcePackStore.read(file));
        Files.writeString(file, "[\"legacy.zip\"]");
        assertEquals(List.of("legacy.zip"), ResourcePackStore.read(file));
    }

    @Test void rejectsPartialOrMalformedSelections() throws IOException {
        var file = root.resolve("packs.json");
        for (var invalid : List.of("", "{}", "{\"other\":[]}", "{\"selected\":null}", "{\"selected\":[1]}",
                "{\"selected\":[\"base.zip\",", "{\"selected\":[],\"selected\":[]}", "[] trailing")) {
            Files.writeString(file, invalid);
            assertThrows(IOException.class, () -> ResourcePackStore.read(file), invalid);
        }
    }

    @Test void failedReplacementPreservesDestinationAndRemovesTemporaryFile() throws IOException {
        var destination = Files.createDirectory(root.resolve("packs.json"));
        Files.writeString(destination.resolve("existing"), "keep");
        assertThrows(IOException.class, () -> ResourcePackStore.write(destination, List.of("test")));
        assertEquals("keep", Files.readString(destination.resolve("existing")));
        try (var children = Files.list(root)) {
            assertEquals(List.of(destination), children.toList());
        }
    }
}
