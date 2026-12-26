package org.moddedmite.fishloader.builtin.worldgen.game;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Constant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PackSessionTest {
    @TempDir Path root;
    final WorldgenPacks<String> loader = new WorldgenPacks<>(Identifier::toString,DensityTypes::new);
    final Identifier id = Identifier.parse("test:a");

    private Path write(Path pack, String name, String json) throws IOException {
        Path data = pack.resolve("data");
        Path dir = Files.createDirectories(data.resolve("test/worldgen/density_function"));
        Files.writeString(dir.resolve(name+".json"),json);
        return data;
    }

    @Test void layersAndIsolation() throws Exception {
        try (var jar = FileSystems.newFileSystem(root.resolve("provider.jar"),Map.of("create","true"));
             var first = loader.session(1,WorldgenRandom.Algorithm.LEGACY);
             var second = loader.session(2,WorldgenRandom.Algorithm.LEGACY)) {
            var roots = Map.of("consumer",List.of(write(root,"a","\"test:b\"")),
                    "provider",List.of(write(jar.getPath("/"),"b","2")));
            var save = root.resolve("save");
            write(save,"b","3");
            var one = first.load(WorldgenPacks.discover(roots,roots.keySet(),List.of(save)),x -> {});
            var two = second.load(WorldgenPacks.discover(roots,roots.keySet(),List.of()),x -> {});
            assertEquals(new Constant(3),one.snapshot().densities().get(id));
            assertEquals(new Constant(2),two.snapshot().densities().get(id));
            assertTrue(one.history().values().stream().anyMatch(list -> list.size()==2));
            assertThrows(IllegalStateException.class,loader::current);
            var collision = Map.of("a",roots.get("provider"),"b",List.of(save.resolve("data")));
            assertThrows(IOException.class,() -> first.load(WorldgenPacks.discover(collision,collision.keySet(),List.of()),x -> {}));
            assertSame(one,first.current());
            assertSame(two,second.current());
        }
    }

    @Test void rollback() throws Exception {
        var session = loader.session(1,WorldgenRandom.Algorithm.LEGACY);
        var sources = WorldgenPacks.discover(Map.of("demo",List.of(write(root,"a","1"))),Set.of("demo"),List.of());
        var old = session.load(sources,x -> {});
        assertThrows(IllegalStateException.class,() -> session.load(sources,x -> { throw new IllegalStateException(); }));
        for (var invalid : List.of("\"test:missing\"","\"test:a\"","{")) {
            write(root,"a",invalid);
            assertThrows(IllegalArgumentException.class,() -> session.load(sources,x -> {}));
            assertSame(old,session.current());
        }
        session.close();
        assertThrows(IllegalStateException.class,session::current);
        assertThrows(IllegalStateException.class,() -> session.load(sources,x -> {}));
    }
}
