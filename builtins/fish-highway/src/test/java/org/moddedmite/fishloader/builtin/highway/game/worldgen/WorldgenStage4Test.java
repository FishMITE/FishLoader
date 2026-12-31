package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.util.*;
import net.minecraft.NBTTagCompound;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.Feature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionDefinition;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.BiomeSourceBindingTest.DIM;

class WorldgenStage4Test {
    @TempDir Path data;

    private static final ProtoChunk.Tags<NBTTagCompound> NO_TAGS = new ProtoChunk.Tags<>() {
        @Override public NBTTagCompound copy(NBTTagCompound tag) { throw new AssertionError(); }
        @Override public Feature.Pos position(NBTTagCompound tag) { throw new AssertionError(); }
    };

    @Test
    void dimensionTypeEndSkyboxAttributesTimelinesAndClock() {
        var json = JsonParser.parseString("""
                {
                  "min_y": 0,
                  "height": 256,
                  "logical_height": 256,
                  "has_skylight": false,
                  "has_ceiling": false,
                  "coordinate_scale": 1.0,
                  "ambient_light": 0.25,
                  "skybox": "end",
                  "has_fixed_time": true,
                  "attributes": {
                    "minecraft:visual/sky_color": "#102030",
                    "minecraft:visual/fog_color": 1052688,
                    "minecraft:visual/sun_angle": 90,
                    "minecraft:visual/cloud_height": 128.0,
                    "minecraft:gameplay/sky_light_level": 12,
                    "minecraft:gameplay/water_evaporates": true,
                    "minecraft:gameplay/fast_lava": true,
                    "minecraft:gameplay/villager_activity": "minecraft:work"
                  },
                  "timelines": ["minecraft:day"],
                  "default_clock": "minecraft:overworld"
                }
                """);
        var type = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(DimensionType.Skybox.END, type.skybox());
        assertTrue(type.hasEndFlashes());
        assertEquals(List.of(Identifier.parse("minecraft:day")), type.timelines().right().orElseThrow());
        var tagged = json.deepCopy().getAsJsonObject();
        tagged.addProperty("timelines", "#minecraft:in_overworld");
        var fromTag = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, tagged).getOrThrow();
        assertEquals(Identifier.parse("minecraft:in_overworld"), fromTag.timelines().left().orElseThrow().location());
        assertEquals(Optional.of(Identifier.parse("minecraft:overworld")), type.defaultClock());
        var env = type.environment();
        assertEquals("end", env.skybox());
        assertTrue(env.endSky());
        assertFalse(env.sky());
        assertEquals(0x102030, env.skyColor());
        assertEquals(1052688, env.fogColor());
        assertEquals(90f, env.sunAngle());

        var encoded = DimensionType.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, type).getOrThrow();
        var roundTripped = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(type, roundTripped);

        assertThrows(IllegalArgumentException.class, () ->
                new DimensionEnvironment("void", 0, -1, -1, -1));
    }

    @Test
    void selectedSurfaceNoiseIsFrozenInEachSnapshot() throws Exception {
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 32, 0, 32, true);
        f.source("{\"type\":\"minecraft:fixed\",\"biome\":\"the_end\"}");
        var surface = Identifier.parse("minecraft:surface");
        var defaults = f.loader.capture(f.packs(), DIM);
        assertEquals(-6, defaults.get(WorldgenRegistries.NOISE, surface).baseOctave());
        f.put("minecraft/worldgen/noise/surface", """
                {"base_octave":-3,"octave_count":1}
                """);
        var selected = f.loader.capture(f.packs(), DIM);
        assertEquals(-3, selected.get(WorldgenRegistries.NOISE, surface).baseOctave());
        assertEquals(-6, defaults.get(WorldgenRegistries.NOISE, surface).baseOctave());
        assertEquals(6, selected.get(WorldgenRegistries.NOISE, Identifier.parse("minecraft:surface_secondary")).octaveCount());
    }

    @Test
    void hostSeedDrivesGenerationAcrossStems() throws Exception {
        var states = List.of("air", "rock", "water", "lava", "ore");
        var palette = new ChunkTerrainBuilder.Palette<>("air", "water", "lava", "rock",
                s -> !s.equals("air") && !s.equals("water") && !s.equals("lava"), s -> false);
        var loader = new WorldgenPacks<String>(Identifier::getPath, DensityTypes::new);
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 32, 0, 32, true);
        f.put("test/dimension/demo", """
                {"type":"test:demo",
                 "generator":{"type":"minecraft:noise","settings":"test:demo",
                 "biome_source":{"type":"fixed","biome":"the_end"}}}
                """);
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"block","result_state":"rock"},
                 "noise_router":{"chunk_surface_level":8,"continents":0,"depth":0,"erosion":0,
                 "final_density":{"type":"gradient","axis":"y","from_coordinate":12,"to_coordinate":13,"from_value":1,"to_value":-1},
                 "ridges":0,"temperature":0,"vegetation":0}}
                """);
        f.put("test/worldgen/feature/v", """
                {"type":"minecraft:scattered_ore","targets":[{"target":{"predicate_type":"minecraft:block_match","block":"rock"},"state":"ore"}],"size":6,"discard_chance_on_air_exposure":0.0}
                """);
        f.put("minecraft/worldgen/biome/the_end", """
                {"carvers":[],"has_precipitation":false,"temperature":0.5,"downfall":0.5,"effects":{"water_color":"#3f76e4"},
                 "features":[[{"feature":"test:v","placement":[
                   {"type":"minecraft:count","count":4},
                   {"type":"minecraft:in_square"},
                   {"type":"minecraft:height_range","height":{"type":"uniform","min_inclusive":{"absolute":1},"max_inclusive":{"absolute":10}}}
                 ]}]]}
                """);

        var saved = loader.capture(f.packs(), DIM);
        var snapA = loader.restore(111L, WorldgenRandom.Algorithm.LEGACY, saved);
        var snapB = loader.restore(222L, WorldgenRandom.Algorithm.LEGACY, saved);
        assertEquals(111L, snapA.densities().randomState().seed());
        assertEquals(222L, snapB.densities().randomState().seed());

        var chunkA = ProtoChunk.generate(snapA.createGenerator(DIM, states, palette, -64), 111L, 0, 0, states, NO_TAGS);
        var replay = loader.restore(111L, WorldgenRandom.Algorithm.LEGACY, saved);
        var chunkB = ProtoChunk.generate(replay.createGenerator(DIM, states, palette, -64), 111L, 0, 0, states, NO_TAGS);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 32; y++) {
            assertEquals(chunkA.getBlockState(x, y, z), chunkB.getBlockState(x, y, z));
        }

        f.put("test/dimension/other", """
                {"type":"test:demo",
                 "generator":{"type":"minecraft:noise","settings":"test:demo",
                 "biome_source":{"type":"fixed","biome":"the_end"}}}
                """);
        WorldgenPacks.Snapshot<String> reloaded;
        try (var session = loader.session(111L, WorldgenRandom.Algorithm.LEGACY)) {
            reloaded = session.load(f.packs(), x -> {}).snapshot();
        }
        assertEquals(111L, reloaded.densities().randomState().seed());
        assertEquals(111L, reloaded.pipelineInput(DIM).seed());
        assertEquals(111L, reloaded.pipelineInput(Identifier.parse("test:other")).seed());
    }

    @Test
    void biomeModifierSnapshotIsolationAndV1Compat() throws Exception {
        var states = List.of("air", "rock", "water", "lava", "m1", "m2");
        var palette = new ChunkTerrainBuilder.Palette<>("air", "water", "lava", "rock",
                s -> !s.equals("air") && !s.equals("water") && !s.equals("lava"), s -> false);
        var loader = new WorldgenPacks<String>(Identifier::getPath, DensityTypes::new);
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 32, 0, 32, true);
        f.source("{\"type\":\"fixed\",\"biome\":\"the_end\"}");
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"block","result_state":"rock"},
                 "noise_router":{"chunk_surface_level":8,"continents":0,"depth":0,"erosion":0,
                 "final_density":{"type":"gradient","axis":"y","from_coordinate":12,"to_coordinate":13,"from_value":1,"to_value":-1},
                 "ridges":0,"temperature":0,"vegetation":0}}
                """);
        f.put("test/worldgen/feature/m1", "{\"type\":\"minecraft:simple_block\",\"state\":\"m1\"}");
        f.put("test/worldgen/placed_feature/m1", """
                {"feature":"test:m1","placement":[{"type":"minecraft:fixed_placement","positions":[[2,13,2]]}]}
                """);
        f.put("test/worldgen/feature/m2", "{\"type\":\"minecraft:simple_block\",\"state\":\"m2\"}");
        f.put("test/worldgen/placed_feature/m2", """
                {"feature":"test:m2","placement":[{"type":"minecraft:fixed_placement","positions":[[3,13,3]]}]}
                """);
        f.put("minecraft/worldgen/biome/the_end", "{\"carvers\":[],\"has_precipitation\":false,\"temperature\":0.5,\"downfall\":0.5,\"effects\":{\"water_color\":\"#3f76e4\"},\"features\":[]}");

        var m1Id = Identifier.parse("test:m1");
        var m2Id = Identifier.parse("test:m2");
        var endId = Identifier.parse("minecraft:the_end");
        var emptyPlan = new BiomeEdits.Plan(List.of(), List.of());

        try {
            // Capture snapshot with live modifier M1
            var planM1 = new BiomeEdits.Plan(List.of(new BiomeEdits.Edit(0, m1Id, true, "pack1:m1")), List.of());
            BiomeEdits.bind(id -> id.equals(endId) ? planM1 : emptyPlan);
            var savedV1 = loader.capture(f.packs(), DIM);
            assertEquals(1, savedV1.biomeModifiers().size());

            // Encode + decode round-trip through JSON (same path as DimensionSnapshots)
            var encodedV1 = WorldgenPacks.SavedPack.CODEC.encodeStart(JsonOps.INSTANCE, savedV1).getOrThrow();
            var decodedV1 = WorldgenPacks.SavedPack.CODEC.parse(JsonOps.INSTANCE, encodedV1).getOrThrow();

            // Mutate live BiomeEdits to point to a missing feature — KEEP_EXISTING restore must stay isolated
            var brokenPlan = new BiomeEdits.Plan(List.of(new BiomeEdits.Edit(0, Identifier.parse("test:gone"), true, "packX:gone")), List.of());
            BiomeEdits.bind(id -> id.equals(endId) ? brokenPlan : emptyPlan);

            var snapV1 = loader.restore(42L, WorldgenRandom.Algorithm.LEGACY, decodedV1);
            var protoV1 = ProtoChunk.generate(snapV1.createGenerator(DIM, states, palette, -64), 42L, 0, 0, states, NO_TAGS);
            assertEquals("m1", protoV1.getBlockState(2, 13, 2));
            assertEquals("air", protoV1.getBlockState(3, 13, 3));

            // NEW_CHUNKS_ONLY re-capture with M2 produces a distinct snapshot with M2 only
            var planM2 = new BiomeEdits.Plan(List.of(new BiomeEdits.Edit(0, m2Id, true, "pack2:m2")), List.of());
            BiomeEdits.bind(id -> id.equals(endId) ? planM2 : emptyPlan);
            var savedV2 = loader.capture(f.packs(), DIM);
            var encodedV2 = WorldgenPacks.SavedPack.CODEC.encodeStart(JsonOps.INSTANCE, savedV2).getOrThrow();
            assertNotEquals(encodedV1, encodedV2);
            var snapV2 = loader.restore(42L, WorldgenRandom.Algorithm.LEGACY, savedV2);
            var protoV2 = ProtoChunk.generate(snapV2.createGenerator(DIM, states, palette, -64), 42L, 0, 0, states, NO_TAGS);
            assertEquals("air", protoV2.getBlockState(2, 13, 2));
            assertEquals("m2", protoV2.getBlockState(3, 13, 3));

            // Legacy v1 SavedPack JSON without "biome_modifiers" field still parses with empty map
            var legacyJson = encodedV1.getAsJsonObject().deepCopy();
            legacyJson.remove("biome_modifiers");
            var legacyDecoded = WorldgenPacks.SavedPack.CODEC.parse(JsonOps.INSTANCE, legacyJson).getOrThrow();
            assertTrue(legacyDecoded.biomeModifiers().isEmpty());
        } finally {
            BiomeEdits.bind(id -> emptyPlan);
        }
    }
}
