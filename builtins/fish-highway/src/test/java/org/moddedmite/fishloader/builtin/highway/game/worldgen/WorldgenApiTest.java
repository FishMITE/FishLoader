package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.net.URL;
import java.util.jar.JarFile;
import java.net.URLClassLoader;
import java.nio.file.*;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class WorldgenApiTest {
    @TempDir Path tmp;

    private Path compile(String name, Path dependency, String... sources) throws Exception {
        var src = Files.createDirectory(tmp.resolve(name));
        var output = Files.createDirectory(src.resolve("classes"));
        var args = new java.util.ArrayList<>(java.util.List.of("-proc:none", "-classpath",
                dependency.toString(), "-d", output.toString()));
        for (String file : sources) {
            var path = src.resolve(Path.of(file + ".java").getFileName());
            try (var stream = getClass().getResourceAsStream("/worldgen-m0/" + file + ".java")) {
                Files.copy(stream, path);
            }
            args.add(path.toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)), name);
        return output;
    }

    private static void run(Path api, Path caller, String name) throws Exception {
        try (var parent = new URLClassLoader(new URL[]{api.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
             var child = new URLClassLoader(new URL[]{caller.toUri().toURL()}, parent)) {
            assertThrows(ClassNotFoundException.class, () -> parent.loadClass("net.minecraft.World"));
            var type = child.loadClass(name);
            assertSame(child, type.getClassLoader());
            assertSame(parent, type.getInterfaces()[0].getClassLoader());
            type.getMethod("run").invoke(null);
        }
    }

    @Test void publishGeneratorWithoutLegacyAdapters() throws Exception {
        for (String name : new String[]{"jar", "shadowJar"}) {
            try (var jar = new JarFile(System.getProperty("fish.test." + name))) {
                var root = "org/moddedmite/fishloader/builtin/";
                assertFalse(jar.stream().anyMatch(e -> e.getName().startsWith(root+"worldgen/api/ChunkSource")
                        || e.getName().startsWith(root+"dimensions/game/GeneratedTerrain")
                        || e.getName().equals(root+"dimensions/game/Dimensions$Factory.class")));
                for (String legacy : new String[]{"worldgen/", "dimensions/", "datagen/", "events/"}) {
                    assertFalse(jar.stream().anyMatch(e -> e.getName().startsWith(root + legacy)), legacy);
                }
                assertNotNull(jar.getJarEntry(root+"highway/api/dimensions/DimensionManifest.class"));
                assertNotNull(jar.getJarEntry(root+"highway/api/network/SpawnData.class"));
                assertNull(jar.getJarEntry("net/minecraft/world/entity/SpawnData.class"));
                assertNotNull(jar.getJarEntry(root+"highway/game/dimensions/ChunkGeneratorFactory.class"));
                assertNotNull(jar.getJarEntry(root+"highway/api/worldgen/StructureStartData.class"));
                assertNull(jar.getJarEntry("net/minecraft/world/level/levelgen/structure/StructureStartData.class"));
                assertNull(jar.getJarEntry(root+"highway/game/serialization/SerializableChunkData.class"));
                for (String path : new String[]{
                        "world/level/LevelHeightAccessor", "world/ticks/TickContainerAccess",
                        "world/level/chunk/ProtoChunk", "server/level/WorldGenRegion",
                        "world/level/chunk/status/ChunkPyramid", "world/level/chunk/status/ChunkStatusTasks",
                        "world/level/chunk/status/ChunkStatus", "world/level/chunk/status/ChunkStep",
                        "world/level/lighting/LevelLightEngine", "world/level/levelgen/structure/StructureStart",
                        "world/level/biome/NoiseBiomeChunk", "world/level/chunk/storage/SerializableChunkData",
                        "world/level/levelgen/feature/FeatureTypes", "world/level/levelgen/placement/PlacementModifierTypes",
                        "world/level/levelgen/structure/templatesystem/StructureProcessorTypes"}) {
                    assertNotNull(jar.getJarEntry("net/minecraft/"+path+".class"),path);
                    var file = path.substring(path.lastIndexOf('/'))+".class";
                    assertNull(jar.getJarEntry(root+"highway/api/worldgen"+file));
                    assertNull(jar.getJarEntry(root+"highway/game/worldgen"+file));
                }
            }
        }
    }

    @Test void compileAndRunGenerator() throws Exception {
        for (String name : new String[]{"api", "jar", "shadowJar"}) {
            var current = Path.of(System.getProperty("fish.test." + name));
            run(current, compile(name, current, "GeneratorCaller"), "GeneratorCaller");
        }
    }
}
