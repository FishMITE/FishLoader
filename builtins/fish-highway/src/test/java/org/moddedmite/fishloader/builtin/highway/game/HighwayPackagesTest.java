package org.moddedmite.fishloader.builtin.highway.game;

import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HighwayPackagesTest {
    @Test void packagedGameRootOnlyContainsHighwayAndItsNestedClasses() throws Exception {
        var root = "org/moddedmite/fishloader/builtin/highway/game/";
        for (var archive : new String[]{"jar", "shadowJar"}) {
            try (var jar = new JarFile(System.getProperty("fish.test." + archive))) {
                var misplaced = jar.stream().map(entry -> entry.getName())
                        .filter(path -> path.startsWith(root) && path.endsWith(".class"))
                        .map(path -> path.substring(root.length()))
                        .filter(file -> !file.contains("/") && !file.equals("Highway.class") && !file.startsWith("Highway$"))
                        .toList();
                assertTrue(misplaced.isEmpty(), () -> archive + " " + misplaced);
                for (var type : new String[]{"Highway", "registry/VanillaBindings", "registry/ConstructionContext",
                        "entity/EntityBindings", "item/map/MapSamples", "resources/HighwayResourceManager",
                        "reload/HighwayResourceReload", "chunk/ExtendedChunk"}) {
                    assertNotNull(jar.getJarEntry(root + type + ".class"), type);
                }
                assertNotNull(jar.getJarEntry("net/minecraft/tags/TagLoader.class"));
            }
        }
    }
}
