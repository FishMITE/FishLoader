package org.moddedmite.fishloader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.GameFixture.*;
import static org.moddedmite.fishloader.GameProcess.*;

class LaunchTest {
    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void dataRegistration(String side, @TempDir Path dir) throws Exception {
        String mods = System.getProperty("probe.highwayRegistrationMod") + File.pathSeparator + System.getProperty("probe.eventPeer");
        for (String kind : java.util.List.of("assets", "data")) {
            String id = "only_" + kind;
            Path root = dir.resolve(id);
            Files.createDirectories(root.resolve(kind).resolve(id));
            if (kind.equals("assets")) {
                Files.writeString(root.resolve("pack.mcmeta"), """
                        {"pack":{"description":"Asset fixture","min_format":104,"max_format":104}}
                        """);
                Files.writeString(root.resolve("assets/only_assets/sounds.json"), "{}");
            } else {
                Files.writeString(root.resolve("data/only_data/hidden.json"), "{}");
            }
            Files.writeString(root.resolve("fish.mod.json"), """
                    {"schemaVersion":1,"id":"%s","version":"1.0.0"}
                    """.formatted(id));
            mods += File.pathSeparator + root;
        }
        run(dir, classpath(side), Map.of("minecraft.path", GAME, "fabric.addMods", mods,
                "java.awt.headless", "true", "probe.datagen", "true"),
                "smoke.HighwayProbe", side, "datagen").expect("DATA_REGISTRATION_VERIFIED " + side,
                        side.equals("client") ? "CLIENT_REGISTRIES_VERIFIED" : "SERVER_REGISTRIES_VERIFIED");
        if (Files.exists(dir.resolve("config"))) {
            try (var files = Files.walk(dir.resolve("config"))) {
                assertEquals(java.util.List.of(), files.filter(Files::isRegularFile).toList());
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"client,true", "server,true", "client,false", "server,false"})
    void eventCoexistence(String side, boolean peerFirst, @TempDir Path dir) throws Exception {
        String highway = System.getProperty("probe.highwayMod");
        String peer = System.getProperty("probe.eventPeer");
        String mods = peerFirst ? peer + File.pathSeparator + highway : highway + File.pathSeparator + peer;
        run(dir, classpath(side), Map.of("minecraft.path", GAME, "fabric.addMods", mods,
                "fish.debug.disableModIds", "fish-legacy", "fish.debug.highway", "events,conditions"),
                "smoke.HighwayProbe", side).expect("EVENT_PEER_VERIFIED", "EVENT_SETUP_COMPLETE",
                "mod=event_peer bus=game", "mod=highway_example bus=mod", "CONDITIONAL_DATA_VERIFIED peer=true");
        var reports = dir.resolve("debug/conditions");
        assertTrue(Files.readString(reports.resolve("applied.json")).contains("example:spell_registered"));
        assertFalse(Files.readString(reports.resolve("skipped.json")).contains("example:without_peer"),
                "Tag files do not participate in condition filtering");
        assertTrue(Files.readString(reports.resolve("dependencies.json")).contains("#minecraft:item example:peer"));
        assertEquals("[]", Files.readString(reports.resolve("errors.json")));
    }

    @ParameterizedTest
    @CsvSource({"duplicate,Duplicate registration", "cycle,Circular reference", "orphan,Unbound dependency"})
    void registryConflict(String mode, String reason, @TempDir Path dir) throws Exception {
        String mods = System.getProperty("probe.highwayMod") + File.pathSeparator + System.getProperty("probe.eventPeer");
        run(dir, classpath("server"), Map.of("minecraft.path", GAME, "fabric.addMods", mods,
                "fish.debug.disableModIds", "fish-legacy", "probe.registryFailure", mode),
                "smoke.HighwayProbe", "server").expect("REGISTRY_REJECTED", reason);
        String report = Files.readString(dir.resolve("debug/registries/conflicts.json"));
        assertTrue(report.contains(reason), report);
        if (mode.equals("duplicate")) {
            for (String part : new String[]{"event_peer", "highway_example", "EventProbe.java:", "EventPeer.java:"})
                assertTrue(report.contains(part), report);
        }
    }

    @Test
    void registryServerData(@TempDir Path dir) throws Exception {
        var assets = dir.resolve("only_assets");
        Files.createDirectories(assets.resolve("assets/only_assets/lang"));
        Files.writeString(assets.resolve("fish.mod.json"), """
                {"schemaVersion":1,"id":"only_assets","version":"1.0.0"}
                """);
        Files.writeString(assets.resolve("assets/only_assets/lang/en_us.json"), """
                {"probe.only_assets":"Assets only"}
                """);
        var modPack = Files.createDirectories(dir.resolve("mod-pack/data/probe/tags/item"));
        Files.writeString(modPack.resolve("reload.json"), "{\"values\":[\"example:tin\"]}");
        String mods = System.getProperty("probe.eventPeer") + File.pathSeparator + System.getProperty("probe.highwayMod");
        run(dir.resolve("game"), classpath("server"), Map.of("minecraft.path", GAME,
                "fabric.addMods", mods + File.pathSeparator + assets + File.pathSeparator + FIXTURES.resolve("data-maps"),
                "fish.debug.disableModIds", "fish-legacy",
                "probe.packRoot", dir.resolve("mod-pack")), "smoke.HighwayProbe", "server")
                .expect("Archery verified", "MITE data maps verified", "Technology chain verified", "Server data sessions verified", "Peer reload dependency verified",
                        "Reloaded game data 100 times and verified rollback");
    }

    @Test
    void registryOrder(@TempDir Path dir) throws Exception {
        String highway = System.getProperty("probe.highwayMod");
        String peer = System.getProperty("probe.eventPeer");
        for (boolean first : new boolean[]{false, true}) {
            String mods = first ? peer + File.pathSeparator + highway : highway + File.pathSeparator + peer;
            Path game = dir.resolve("game-" + first);
            Path report = game.resolve("debug");
            run(game, classpath("server"), Map.of("minecraft.path", GAME,
                    "fabric.addMods", mods, "fish.debug.disableModIds", "fish-legacy",
                    "fish.debug.highway", "registries,conditions"), "smoke.HighwayProbe", "server").expect("EVENT_PEER_VERIFIED");
            assertTrue(Files.readString(report.resolve("registries/deferred.json")).contains("event_peer:token"));
            assertTrue(Files.readString(report.resolve("registries/index.json")).contains("example:spell_registered"));
            assertTrue(Files.readString(report.resolve("conditions/index.json")).contains("\"success\":true"));
            assertTrue(Files.readString(report.resolve("registries/dependencies.json")).contains("example:deferred_ore"));
            assertTrue(Files.readString(report.resolve("registries/conflicts.json")).contains("FROZEN"));
        }
        assertEquals(-1L, Files.mismatch(dir.resolve("game-false/debug/registries/index.json"),
                dir.resolve("game-true/debug/registries/index.json")));
    }

    @Test
    void highwayFurnaceConflict(@TempDir Path dir) throws Exception {
        run(dir, classpath("server"), Map.of("minecraft.path", GAME, "fish.debug.disableModIds", "fish-legacy",
                "fabric.addMods", System.getProperty("probe.highwayMod")),
                "smoke.HighwayProbe", "server", "furnaceConflict").expect("Furnace conflict resolved");
    }

    @Test
    void generatedClientAssets() throws Exception {
        var root = BUILD.resolve("worldgen-pack-test");
        try (var files = Files.walk(root.resolve("assets"));
             var registration = new java.util.jar.JarFile(System.getProperty("probe.highwayRegistrationMod"))) {
            var assets = files.filter(Files::isRegularFile).toList();
            assertFalse(assets.isEmpty());
            assertFalse(registration.stream().anyMatch(entry -> entry.getName().startsWith("assets/")));
            for (var property : java.util.List.of("probe.highwayMod", "probe.worldgenMod")) {
                if (property.equals("probe.worldgenMod") && Boolean.getBoolean("probe.externalWorldgen")) continue;
                try (var jar = new java.util.jar.JarFile(System.getProperty(property))) {
                    var names = jar.stream().map(java.util.jar.JarEntry::getName).toList();
                    for (var file : assets) {
                        var path = root.relativize(file);
                        var name = path.toString().replace(File.separatorChar, '/');
                        assertFalse(Files.exists(FIXTURES.resolve("highway").resolve(path)), "Handwritten duplicate " + name);
                        assertEquals(1, java.util.Collections.frequency(names, name), property + " " + name);
                        try (var input = jar.getInputStream(jar.getJarEntry(name))) {
                            assertArrayEquals(Files.readAllBytes(file), input.readAllBytes(), property + " " + name);
                        }
                    }
                }
            }
        }
    }

    @Test
    void worldgenDistribution() throws Exception {
        try (var jar = new java.util.jar.JarFile(System.getProperty("probe.worldgenMod"))) {
            for (String name : new String[]{"fish.mod.json", "example/WorldgenMod.class",
                    "assets/example/textures/block/copper_ore.png", "assets/example/textures/block/copper_ore_active.png",
                    "assets/example/textures/item/copper_ingot.png",
                    "assets/example/blockstates/copper_ore.json", "assets/example/items/copper_ore.json",
                    "assets/example/models/block/copper_ore.json", "assets/example/models/block/copper_ore_active.json",
                    "assets/example/models/item/copper_ingot.json", "assets/example/items/copper_ingot.json",
                    "assets/example/lang/en_us.json", "assets/example/lang/zh_cn.json",
                    "data/example/tags/item/copper.json", "data/example/recipe/shaped.json",
                    "data/example/loot_table/blocks/copper_ore.json", "data/example/loot_table/entities/zombie.json",
                    "data/example/advancement/copper.json", "data/example/advancement/craft.json",
                    "assets/example/particles/copper_spark.json", "assets/minecraft/atlases/particles.json", "assets/example/sounds.json", "assets/example/sounds/copper.ogg",
                    "data/example/loot_table/chests/sample.json", "data/example/loot_table/copper.json",
                    "data/example/recipe/shapeless.json", "data/example/recipe/smelt_copper.json",
                    "example/AtHeight.class", "example/Pillar.class", "example/SymmetricPair.class",
                    "example/PaintAbove.class", "data/example/worldgen/noise_settings/wet.json",
                    "data/example/worldgen/feature/pillar.json", "data/example/worldgen/placed_feature/pillar.json",
                    "data/example/loot_modifiers/zombie_bonus.json",
                    "data/example/neoforge/biome_modifier/plain_ore.json",
                    "data/example/neoforge/structure_modifier/post_pigs.json",
                    "data/example/worldgen/processor_list/paint.json"}) {
                assertNotNull(jar.getEntry(name),name);
            }
            assertNull(jar.getEntry("data/neoforge/loot_modifiers/global_loot_modifiers.json"));
            for (String name : new String[]{"example/ExampleData.class", "example/WorldgenData.class",
                    "example/VerifyWorldgen.class", "example/VerifyRegion.class",
                    "META-INF/services/org.moddedmite.fishloader.builtin.highway.game.datagen.DataEntrypoint"}) {
                assertNull(jar.getEntry(name),name);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void worldgenExternalMod(String side, @TempDir Path dir) throws Exception {
        run(dir, classpath(side), Map.of("minecraft.path", GAME, "probe.reloadExternal", "true",
                "fabric.addMods", System.getProperty("probe.worldgenMod")), "smoke.WorldgenProbe", side)
                .expect("External reload 1", "External reload 2", "Worldgen pack chunk verified", "Worldgen external mod verified", "MITE generator sample verified");
    }

    @Test
    void worldgenTwoConsumers(@TempDir Path dir) throws Exception {
        String mods = System.getProperty("probe.samplerMod") + File.pathSeparator + System.getProperty("probe.worldgenMod");
        run(dir, classpath("server"), Map.of("minecraft.path", GAME, "fabric.addMods", mods),
                "smoke.WorldgenProbe", "server")
                .expect("Worldgen pack chunk verified", "Worldgen external mod verified", "Sampler verified", "MITE generator sample verified");
    }

    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void worldgenUnused(String side, @TempDir Path dir) throws Exception {
        var result = run(dir, classpath(side), Map.of("minecraft.path", GAME), "smoke.WorldgenProbe", side);
        result.expect("MITE generator sample verified");
        if (side.equals("client")) result.expect("Client column lifecycle verified",
                "Client mesh queue verified 24","Client mesh queue verified 16");
        assertFalse(result.output().contains("Worldgen external mod verified"));
        assertFalse(result.output().contains("Sampler verified"));
    }

    @Test
    void highwayWorldRoundTrip(@TempDir Path dir) throws Exception {
        var saves = Files.createDirectory(dir.resolve("saves"));
        var primary = saves.resolve("world/level.dat");
        var backup = saves.resolve("world/level.dat_old");
        var properties = Map.of("minecraft.path", GAME);
        String expanded = null;
        for (String mode : new String[]{"write", "expand", "missing", "reload"}) {
            String side = mode.equals("write") || mode.equals("reload") ? "client" : "server";
            var previous = mode.equals("missing") ? Files.readAllBytes(primary) : null;
            var old = mode.equals("missing") ? Files.readAllBytes(backup) : null;
            var result = run(dir.resolve(mode), classpath(side), properties, "smoke.HighwayWorldProbe",
                    side, mode, saves.toString());
            result.expect("Highway world " + mode + " verified");
            var match = java.util.regex.Pattern.compile("World copper slot (\\d+)").matcher(result.output());
            assertTrue(match.find());
            if (mode.equals("expand")) expanded = match.group(1);
            if (mode.equals("reload")) assertNotEquals(expanded, match.group(1));
            if (previous != null) {
                assertArrayEquals(previous, Files.readAllBytes(primary));
                assertArrayEquals(old, Files.readAllBytes(backup));
            }
        }
    }

    @Test
    void highwayExtendedSection(@TempDir Path dir) throws Exception {
        run(dir, classpath("server"), Map.of("minecraft.path", GAME, "fabric.addMods", FIXTURES.resolve("stack")),
                "smoke.HighwaySectionProbe", "server", "extended").expect("Extended section verified");
    }

    @Test
    void highwaySectionRoundTrip(@TempDir Path dir) throws Exception {
        var world = Files.createDirectory(dir.resolve("world"));
        var properties = Map.of("minecraft.path", GAME, "fabric.addMods", FIXTURES.resolve("stack"));
        var region = world.resolve("region/r.0.0.mca");
        var village = world.resolve("data/Village.dat");
        var slots = new java.util.HashSet<String>();
        for (String mode : new String[]{"write", "missing", "read", "reload"}) {
            String side = mode.equals("read") ? "client" : "server";
            byte[] before = mode.equals("missing") ? Files.readAllBytes(region) : null;
            byte[] metadata = mode.equals("missing") ? Files.readAllBytes(world.resolve("level.dat")) : null;
            byte[] structures = mode.equals("missing") ? Files.readAllBytes(village) : null;
            var result = run(dir.resolve(mode), classpath(side), properties, "smoke.HighwaySectionProbe",
                    side, mode, world.toString());
            result.expect("Highway section " + mode + " verified", "Highway block references " + mode + " verified");
            if (before != null) {
                assertArrayEquals(metadata, Files.readAllBytes(world.resolve("level.dat")));
                assertArrayEquals(before, Files.readAllBytes(region));
                assertArrayEquals(structures, Files.readAllBytes(village));
            } else {
                var match = java.util.regex.Pattern.compile("Copper block slot (\\d+)").matcher(result.output());
                assertTrue(match.find());
                assertTrue(slots.add(match.group(1)), "Block ID must change between launches");
            }
        }
    }

    @Test
    void highwayNetworkRoundTrip(@TempDir Path dir) throws Exception {
        for (String side : new String[]{"server", "client"}) {
            run(dir.resolve(side), classpath(side), Map.of("minecraft.path", GAME, "fabric.addMods", FIXTURES.resolve("stack")),
                    "smoke.HighwayNetworkProbe",
                    side, dir.toString()).expect("Highway network " + side + " verified");
        }
        for (String mode : new String[]{"otherComponents", "otherDefaults"}) {
            run(dir.resolve(mode), classpath("client"), Map.of("minecraft.path", GAME,
                    "fabric.addMods", FIXTURES.resolve("stack"), "probe." + mode, true),
                    "smoke.HighwayNetworkProbe", "client", dir.toString()).expect("Highway rejected incompatible components");
        }
        run(dir.resolve("tags"), classpath("client"), Map.of("minecraft.path", GAME,
                "fabric.addMods", FIXTURES.resolve("tag-change"), "probe.otherTags", true),
                "smoke.HighwayNetworkProbe", "client", dir.toString()).expect("Highway accepted different bootstrap tags");
        run(dir.resolve("colors"), classpath("client"), Map.of("minecraft.path", GAME, "probe.otherColors", true),
                "smoke.HighwayNetworkProbe", "client", dir.toString()).expect("Highway rejected incompatible state definition");
        run(dir.resolve("mismatch"), classpath("client"), Map.of("minecraft.path", GAME, "probe.extraField", true),
                "smoke.HighwayNetworkProbe", "client", dir.toString()).expect("Highway rejected incompatible entity layout");
    }

    @Test
    void highwayStatRoundTrip(@TempDir Path dir) throws Exception {
        var properties = Map.of("minecraft.path", GAME);
        for (String mode : new String[]{"write", "missing", "read"}) {
            String side = mode.equals("missing") ? "server" : "client";
            run(dir.resolve(mode), classpath(side), properties, "smoke.HighwayStatProbe",
                    side, mode, dir.toString()).expect("Highway statistics " + mode + " verified");
        }
    }

    @Test
    void highwayEntityRoundTrip(@TempDir Path dir) throws Exception {
        var path = dir.resolve("entities.dat");
        var properties = Map.of("minecraft.path", GAME, "fabric.addMods", FIXTURES.resolve("stack"));
        run(dir.resolve("write"), classpath("server"), properties, "smoke.HighwayEntityProbe",
                "server", "write", path.toString()).expect("Highway entities write verified");
        byte[] original = Files.readAllBytes(path);
        run(dir.resolve("missing"), classpath("server"), properties, "smoke.HighwayEntityProbe",
                "server", "missing", path.toString()).expect("Highway entities missing verified");
        assertArrayEquals(original, Files.readAllBytes(path));
        run(dir.resolve("read"), classpath("client"), properties, "smoke.HighwayEntityProbe",
                "client", "read", path.toString()).expect("Highway entities read verified");
    }

    @Test
    void highwayStackRoundTrip(@TempDir Path dir) throws Exception {
        var path = dir.resolve("items.dat");
        var properties = Map.of("minecraft.path", GAME, "fish.debug.disableModIds", "fish-legacy,fish-fixes",
                "fabric.addMods", FIXTURES.resolve("stack"));
        run(dir.resolve("write"), classpath("server"), properties, "smoke.HighwaySaveProbe",
                "server", "write", path.toString()).expect("Highway stack write verified");
        byte[] original = Files.readAllBytes(path);
        run(dir.resolve("missing"), classpath("server"), properties, "smoke.HighwaySaveProbe",
                "server", "missing", path.toString()).expect("Highway stack missing verified");
        assertArrayEquals(original, Files.readAllBytes(path));
        run(dir.resolve("read"), classpath("client"), properties, "smoke.HighwaySaveProbe",
                "client", "read", path.toString()).expect("Highway stack read verified");
    }

    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void highwayAutomaticFreeze(String side, @TempDir Path dir) throws Exception {
        if (side.equals("client")) {
            var interrupted = Files.createDirectories(dir.resolve("saves/interrupted"));
            Files.createFile(interrupted.resolve("level.dat_new"));
        }
        run(dir, classpath(side), Map.of("minecraft.path", GAME,
                "fabric.addMods", FIXTURES.resolve("freeze")),
                "smoke.HighwayProbe", side, "automatic").expect("Highway automatic freeze verified on " + side);
        assertFalse(Files.exists(dir.resolve("debug/registries")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void highwayBeforeGameWithoutLegacy(String side, @TempDir Path dir) throws Exception {
        var mods = System.getProperty("probe.highwayMod");
        if (side.equals("client")) {
            Files.writeString(dir.resolve("fish.mod.json"), """
                    {"schemaVersion":1,"id":"filter_only","version":"1.0.0"}
                    """);
            Files.writeString(dir.resolve("pack.mcmeta"), """
                    {"filter":{"block":[{"namespace":"example","path":"textures/hidden[.]png"}]}}
                    """);
            mods += File.pathSeparator + dir;
        }
        var output = run(BUILD.resolve("smoke/highway").resolve(side), classpath(side), Map.of(
                "minecraft.path", GAME, "fish.debug.disableModIds", "fish-legacy",
                "fabric.addMods", mods, "probe.filterOnly", side.equals("client")
        ), "smoke.HighwayProbe", side);
        if (side.equals("client")) output.expect("Unified achievements verified 62 dual 1");
        output.expect("EVENT_SETUP_COMPLETE", "CONDITIONAL_DATA_VERIFIED peer=false",
                "Highway verified minecraft:block slots=221", "Highway verified minecraft:item slots=667",
                "Highway custom item verified", "Highway external mod verified", "Highway registration safeguards verified", "Generated smelting verified");
    }

    @ParameterizedTest
    @CsvSource({"client,early", "server,early", "client,main", "server,main", "server,mapped", "client,conflict", "server,orphan"})
    void highwayWithLegacy(String side, String order) throws Exception {
        Path dir = BUILD.resolve("smoke/highway").resolve(side + "-" + order);
        Path ids = Files.createDirectories(dir.resolve("config/id"));
        if (side.equals("server") && order.equals("main")) {
            Files.writeString(ids.resolve("!ranges.cfg"), "fresh:ITEM=31487,1\n");
            Files.writeString(ids.resolve("fresh.cfg"), "");
        }
        Files.writeString(ids.resolve("compat.cfg"), """
                [entity]
                future=542
                [block]
                ore=3000
                second=3001
                [item]
                ingot=4096
                direct=5000
                later=4097
                """);
        var legacyKeys = Files.createDirectories(dir.resolve("config/fish-highway"));
        Files.writeString(legacyKeys.resolve("legacy-entities.json"), "{\"OldProjectile\":\"compat:old_projectile\"}");
        Files.writeString(legacyKeys.resolve("legacy-block-entities.json"), "{\"OldStorage\":\"compat:old_storage\"}");
        Files.writeString(legacyKeys.resolve("legacy-blocks.json"), "{\"3005\":\"compat:aliased_block\"}");
        Files.writeString(legacyKeys.resolve("legacy-items.json"), "{\"3005\":\"compat:aliased_block\"}");
        if (order.equals("mapped") || order.equals("conflict")) {
            var config = legacyKeys;
            if (order.equals("mapped")) Files.writeString(config.resolve("legacy-block-entities.json"),
                    "{\"OldStorage\":\"compat:custom_storage\"}");
            Files.writeString(config.resolve("legacy-items.json"), order.equals("mapped")
                    ? """
                      {"6000":"compat:manual", "3005":"compat:aliased_block", "4098":"compat:reserved"}
                      """
                    : """
                      {"6000":"wrong:manual", "3005":"compat:aliased_block"}
                      """);
        }
        var result = run(dir, classpath(side), Map.of("minecraft.path", GAME, "fish.debug.highway", "registries",
                "fabric.addMods", System.getProperty("probe.highwayMod")),
                "smoke.HighwayLegacyProbe", side, order);
        if (order.equals("orphan")) {
            result.expect("ORPHAN_ITEM_REJECTED");
            return;
        }
        if (order.equals("conflict")) {
            result.expect("Highway ignored legacy namespace");
            return;
        }
        result.expect("Highway external mod verified", "Highway and legacy verified " + order, "Generated smelting verified");
        var report = dir.resolve("debug/registries");
        assertTrue(Files.readString(report.resolve("block.json")).contains("\"example:copper_ore\""));
        assertTrue(Files.readString(report.resolve("item.json")).contains("\"compat:later\""));
        assertTrue(Files.readString(report.resolve("entity_type.json")).contains("HighwayMod$Projectile"));
        String tags = Files.readString(report.resolve("tags.json"));
        assertTrue(tags.contains("mite:ingots/copper") && tags.contains("example:copper_ingot")
                && tags.contains("mite:copper_ingot") && tags.contains("copper.json"));
        String tiles = Files.readString(report.resolve("block_entity_type.json"));
        assertTrue(tiles.contains("example:copper_ore"));
        assertTrue(tiles.contains(order.equals("mapped") ? "compat:custom_storage" : "compat:old_storage"));
        assertFalse(Files.readString(report.resolve("unresolved.json")).contains("\"item/"));
        assertFalse(Files.readString(report.resolve("aliases.json")).contains("\"item/6100\""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"corrupt", "corruptEntity"})
    void highwayRejectsCorruptSlot(String mode) throws Exception {
        run(BUILD.resolve("smoke/highway/" + mode), classpath("server"), Map.of(
                "minecraft.path", GAME, "fish.debug.disableModIds", "fish-legacy"
        ), "smoke.HighwayProbe", "server", mode).expect("Highway rejected corrupted registry");
    }

    @Test
    void highwayFailedBatch() throws Exception {
        run(BUILD.resolve("smoke/highway/failure"), classpath("server"), Map.of(
                "minecraft.path", GAME, "fish.debug.disableModIds", "fish-legacy"
        ), "smoke.HighwayProbe", "server", "failure").expect("Highway failed batch isolated");
    }

    @Test
    void client() throws Exception {
        launch("client");
    }

    @Test
    void server() throws Exception {
        launch("server");
    }

    private void launch(String side) throws Exception {
        Path dir = BUILD.resolve("smoke/loader").resolve(side);
        // Keep the game path relative while its classpath entry is absolute.
        var output = run(dir, classpath(side), Map.of(
                "minecraft.path", dir.relativize(GAME),
                "fml.dli.main", "smoke.LaunchProbe",
                "fml.dli.env", side,
                "fml.dli.config", FIXTURES.resolve("launch.cfg"),
                "fabric.addMods", lifecycleMod(dir)
        ), "net.xiaoyu233.fml.relaunch.DevLaunchInjector", "cli");
        output.expect("Launch probe passed on " + side, "Public API verified on " + side.toUpperCase(java.util.Locale.ROOT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"fml.mod.json", "fabric.mod.json", "fish.mod.json"})
    void jarServer(String descriptor, @TempDir Path dir) throws Exception {
        // New metadata can still reference legacy APIs with both fallback formats disabled.
        Files.copy(Path.of(System.getProperty("probe.serverJar")), dir.resolve("MITE-HDS.jar"));
        Path mod = dir.resolve("mods/probe");
        Files.createDirectories(mod.resolve("smoke"));
        Files.copy(CLASSES.resolve("smoke/JarServerProbe.class"), mod.resolve("smoke/JarServerProbe.class"));
        Files.copy(FIXTURES.resolve("server/fml.mod.json"), mod.resolve(descriptor));
        if (descriptor.equals("fml.mod.json")) {
            Files.writeString(mod.resolve("fabric.mod.json"), "invalid lower priority metadata");
        }
        Path marker = dir.resolve("preLaunch.json");
        boolean modern = descriptor.equals("fish.mod.json");
        var output = run(dir, System.getProperty("probe.loader"), Map.of(
                "probe.server.marker", marker, "fabric.addMods", mod,
                "fish.debug.disableModIds", modern ? "fish-legacy" : ""
        ), "net.xiaoyu233.fml.relaunch.server.JarMain");
        if (modern) output.expect("Builtin discovery fish-legacy: disabled");
        assertTrue(Files.isRegularFile(marker), "Missing server preLaunch marker");
        assertFalse(Files.exists(dir.resolve("config/fish-video.json")));
    }

    @ParameterizedTest
    @CsvSource({"client,true", "server,true", "client,false", "server,false"})
    @EnabledIfSystemProperty(named = "probe.ricJar", matches = ".+")
    void legacyRic(String side, boolean preload, @TempDir Path dir) throws Exception {
        Files.createDirectories(dir.resolve("config"));
        Files.writeString(dir.resolve("config/RustedIronCore.json"), """
                {"config_version":1,"PreLoadGameObjects":{"value":%s}}
                """.formatted(preload));
        var output = run(dir, classpath(side), Map.of(
                "minecraft.path", GAME,
                "fml.dli.main", "smoke.LaunchProbe",
                "fml.dli.env", side,
                "fml.dli.config", FIXTURES.resolve("launch.cfg"),
                "probe.ric", true,
                "probe.preload", preload,
                "fabric.addMods", System.getProperty("probe.ricJar")
        ), "net.xiaoyu233.fml.relaunch.DevLaunchInjector", "cli");
        output.expect("Launch probe passed on " + side, "RIC registration replay verified");
        assertFalse(output.output().contains("Mixin apply for mod "), output.log()::toString);
    }

    @Test
    void registration(@TempDir Path mod) throws Exception {
        Files.createDirectories(mod.resolve("smoke"));
        try (var classes = Files.newDirectoryStream(CLASSES.resolve("smoke"), "RegistrationSmoke*.class")) {
            for (var file : classes) Files.copy(file, mod.resolve("smoke").resolve(file.getFileName()));
        }
        Files.copy(FIXTURES.resolve("registration/fish.mod.json"), mod.resolve("fish.mod.json"));
        String mods = String.join(File.pathSeparator, mod.toString(), FIXTURES.resolve("lifecycle").toString());
        var output = run(BUILD.resolve("smoke/registration"), mod + File.pathSeparator + classpath("server"),
                Map.of("minecraft.path", GAME, "fabric.addMods", mods), "smoke.RegistrationLauncher");
        output.expect("Registration probe passed");
    }
}
