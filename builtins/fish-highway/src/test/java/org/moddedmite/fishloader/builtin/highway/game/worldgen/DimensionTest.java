package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DimensionTest {
    @TempDir Path save;
    final Identifier a = Identifier.parse("demo:a"), b = Identifier.parse("demo:b");

    @Test void environmentAcrossPacks() throws IOException {
        var base = Path.of(System.getProperty("fish.test.dimensions")).resolve("data");
        var loader = new WorldgenPacks<String>(Identifier::getPath,DensityTypes::new);
        var packs = List.of(new WorldgenPacks.Pack("base",base,0),new WorldgenPacks.Pack("addon",save,1));
        var stem = Files.createDirectories(save.resolve("demo/dimension")).resolve("copy.json");
        Files.copy(base.resolve("probe/dimension/ridge.json"),stem);
        try (var session = loader.session(196,WorldgenRandom.Algorithm.LEGACY)) {
            var loaded = session.load(packs,x -> {});
            var override = Files.createDirectories(save.resolve("probe/dimension_type")).resolve("scaled.json");
            var valid = Files.readString(base.resolve("probe/dimension_type/scaled.json"));
            for (var invalid : List.of(valid.replace("#305080","blue"),valid.replace("180","false"),
                    valid.replace("overworld","void"),valid.replace("sun_angle","unknown"))) {
                Files.writeString(override,invalid);
                var error = assertThrows(IllegalArgumentException.class,() -> session.load(packs,x -> {}));
                assertTrue(error.getMessage().contains("addon"),error.getMessage());
                assertSame(loaded,session.current());
            }
            Files.writeString(override,valid.replace("overworld","end"));
            var withEnd = session.load(packs,x -> {});
            var endType = withEnd.snapshot().lookup().registryOrThrow(WorldgenRegistries.DIMENSION_TYPE.key())
                    .getValueOrThrow(Identifier.parse("probe:scaled"));
            assertEquals(DimensionType.Skybox.END, endType.skybox());
            assertTrue(endType.hasEndFlashes());
            assertTrue(endType.environment().endSky());
            assertFalse(endType.environment().sky());
            var with264Fields = valid.replaceFirst("\\}$",
                    ",\"infiniburn\":\"#minecraft:infiniburn_overworld\",\"monster_spawn_light_level\":0,"
                            + "\"monster_spawn_block_light_limit\":0,\"cardinal_light\":\"default\","
                            + "\"has_ender_dragon_fight\":false}");
            Files.writeString(override, with264Fields);
            assertNotNull(session.load(packs, x -> {}));
            Files.writeString(override,valid);
            Files.writeString(stem,Files.readString(stem).replace("probe:scaled","demo:missing"));
            var error = assertThrows(IllegalArgumentException.class,() -> session.load(packs,x -> {}));
            for (var part : List.of("addon","demo:copy","$.type","demo:missing"))
                assertTrue(error.getMessage().contains(part),error.getMessage());
        }
    }

    @Test void persistent() throws IOException {
        var path = save.resolve("fish-dimensions.tsv");
        DimensionIds.allocate(save,Set.of(),Set.of());
        assertFalse(Files.exists(path));
        assertEquals(Map.of(b,3),DimensionIds.allocate(save,Set.of(b),Set.of(2)));
        Files.createDirectory(save.resolve("DIM3"));
        assertThrows(IOException.class,() -> DimensionIds.allocate(save,Set.of(a),Set.of(2)));
        assertEquals(Map.of(a,4,b,3),DimensionIds.allocate(save,Set.of(b,a),Set.of(2)));
        var old = Files.readString(path);
        assertThrows(IOException.class,() -> DimensionIds.allocate(save,Set.of(a),Set.of(3)));
        assertEquals(old,Files.readString(path));
        Files.writeString(path,old.replace("demo:b","demo:c"));
        assertThrows(IOException.class,() -> DimensionIds.allocate(save,Set.of(b),Set.of()));
    }

    @Test void orphanAndExhaustion() throws IOException {
        var occupied = new HashSet<Integer>();
        for (int i=2;i<=127;i++) occupied.add(i);
        assertThrows(IOException.class,() -> DimensionIds.allocate(save,Set.of(a),occupied));
        Files.createDirectory(save.resolve("DIM2"));
        assertThrows(IOException.class,() -> DimensionIds.allocate(save,Set.of(a),Set.of()));
        assertFalse(Files.exists(save.resolve("fish-dimensions.tsv")));
    }

    @Test void rejectsUnsupportedDimensions() throws IOException {
        assertThrows(IllegalArgumentException.class,() -> new DimensionType(0,256,257,true,false,1,0));
        assertThrows(IllegalArgumentException.class,() -> new DimensionType(0,256,256,true,false,0,0));
        assertEquals(-64,new DimensionType(-64,384,384,true,false,1,0).minY());
        var packs = new WorldgenPacks<String>(Identifier::toString,DensityTypes::new);
        var file = Files.createDirectories(save.resolve("data/demo/dimension")).resolve("a.json");
        Files.writeString(file,"""
                {"type":"demo:missing","generator":{"type":"minecraft:noise","settings":"demo:x",
                "biome_source":{"type":"minecraft:fixed","biome":"demo:b"}}}
                """);
        var e = assertThrows(IllegalArgumentException.class,() ->
                packs.reload(0,WorldgenRandom.Algorithm.LEGACY,List.of(save)));
        assertTrue(e.getMessage().contains("demo:missing"),e.getMessage());
        assertThrows(IllegalStateException.class,packs::current);
    }
}
