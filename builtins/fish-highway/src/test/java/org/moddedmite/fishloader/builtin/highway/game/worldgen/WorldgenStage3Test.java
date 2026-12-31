package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;

import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.BiomeSourceBindingTest.*;

class WorldgenStage3Test {
    @TempDir Path data;

    private static final ProtoChunk.Tags<net.minecraft.NBTTagCompound> NO_TAGS = new ProtoChunk.Tags<>() {
        @Override public net.minecraft.NBTTagCompound copy(net.minecraft.NBTTagCompound tag) { throw new AssertionError(); }
        @Override public Feature.Pos position(net.minecraft.NBTTagCompound tag) { throw new AssertionError(); }
    };

    @Test
    void materialRulesConditionsAndRegistryRefs() throws Exception {
        var states = List.of("air", "rock", "water", "lava", "dirt", "clay", "sand");
        var palette = new ChunkTerrainBuilder.Palette<>("air", "water", "lava", "rock",
                s -> !s.equals("air") && !s.equals("water") && !s.equals("lava"), s -> false);
        var loader = new WorldgenPacks<String>(Identifier::getPath, org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes::new);
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 64, 0, 64, true);
        f.source("{\"type\":\"fixed\",\"biome\":\"the_end\"}");
        f.put("test/worldgen/material_condition/near_surface", """
                {"type":"minecraft:stone_depth","offset":0,"add_surface_depth":false,"secondary_depth_range":0,"surface_type":"floor"}
                """);
        f.put("test/worldgen/material_rule/band_layer", """
                {"type":"minecraft:bandlands","bands":["clay","sand"]}
                """);
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":64},"sea_level":10,
                 "material_rule":{"type":"minecraft:sequence","sequence":[
                   {"type":"minecraft:condition","if_true":{"type":"minecraft:not","invert":{"type":"minecraft:y_above","anchor":{"absolute":4},"surface_depth_multiplier":0,"add_stone_depth":false}},"then_run":{"type":"minecraft:block","result_state":"lava"}},
                   {"type":"minecraft:condition","if_true":"test:near_surface","then_run":{"type":"minecraft:block","result_state":"dirt"}},
                   {"type":"minecraft:condition","if_true":{"type":"minecraft:above_preliminary_surface"},"then_run":"test:band_layer"},
                   {"type":"minecraft:block","result_state":"rock"}
                 ]},
                 "noise_router":{"chunk_surface_level":12,"continents":0,"depth":0,"erosion":0,
                 "final_density":{"type":"gradient","axis":"y","from_coordinate":20,"to_coordinate":21,"from_value":1,"to_value":-1},
                 "ridges":0,"temperature":0,"vegetation":0}}
                """);
        var saved = loader.capture(f.packs(), DIM);
        var snap = loader.restore(7, WorldgenRandom.Algorithm.LEGACY, saved);
        var gen = snap.createGenerator(DIM, states, palette, -64);
        var proto = ProtoChunk.generate(gen, 7, 0, 0, states, NO_TAGS);
        assertEquals("lava", proto.getBlockState(0, 2, 0));
        assertEquals("dirt", proto.getBlockState(0, 20, 0));
        assertTrue(Set.of("clay", "sand").contains(proto.getBlockState(0, 15, 0)));
        assertEquals("rock", proto.getBlockState(0, 8, 0));
    }

    @Test
    void placementsPredicatesProvidersAndGenericFeatures() throws Exception {
        var states = List.of("air", "rock", "water", "lava", "ore", "moss", "stem", "cap", "gem", "tag_block");
        var palette = new ChunkTerrainBuilder.Palette<>("air", "water", "lava", "rock",
                s -> !s.equals("air") && !s.equals("water") && !s.equals("lava"), s -> false);
        var info = new PlacementContext.BlockInfo<String>(
                "air"::equals,
                s -> !s.equals("air") && !s.equals("water") && !s.equals("lava"),
                s -> s.equals("water") || s.equals("lava"),
                s -> s.equals("air") || s.equals("water"),
                "bedrock"::equals,
                (tag, s) -> tag.equals(Identifier.parse("test:special")) && s.equals("tag_block"));
        var loader = new WorldgenPacks<String>(Identifier::getPath,
                org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes::new)
                .withBlockInfo(info);
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 32, 0, 32, true);
        f.source("{\"type\":\"fixed\",\"biome\":\"the_end\"}");
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"block","result_state":"rock"},
                 "noise_router":{"chunk_surface_level":8,"continents":0,"depth":0,"erosion":0,
                 "final_density":{"type":"gradient","axis":"y","from_coordinate":10,"to_coordinate":11,"from_value":1,"to_value":-1},
                 "ridges":0,"temperature":0,"vegetation":0}}
                """);
        f.put("test/fish/worldgen/template/hut", "{\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"state\":\"gem\"}]}");
        f.put("test/worldgen/processor_list/empty", "{\"processors\":[{\"processor_type\":\"minecraft:nop\"}]}");
        f.put("test/worldgen/feature/leaf", "{\"type\":\"minecraft:simple_block\",\"state\":\"moss\"}");
        f.put("test/worldgen/placed_feature/leaf", """
                {"feature":"test:leaf","placement":[]}
                """);
        f.put("test/tags/worldgen/placed_feature/leaves", """
                {"values":["test:leaf"]}
                """);
        f.put("test/worldgen/feature/combo", """
                {"type":"minecraft:sequence","features":[
                  {"feature":{"type":"minecraft:no_op"},"placement":[]},
                  {"feature":{"type":"minecraft:simple_random_selector","features":"#test:leaves"},"placement":[]},
                  {"feature":{"type":"minecraft:disk","state_provider":{"type":"minecraft:simple_state_provider","state":"moss"},
                    "target":{"type":"minecraft:solid"},"radius":2,"half_height":1},"placement":[]},
                  {"feature":{"type":"minecraft:template","templates":[{"weight":1,"data":{"id":"test:hut","rotations":["none"]}}],"processors":"test:empty"},"placement":[]},
                  {"feature":{"type":"minecraft:scattered_ore","targets":[{"target":{"predicate_type":"minecraft:block_match","block":"rock"},"state":"ore"}],
                    "size":6,"discard_chance_on_air_exposure":0.0},
                    "placement":[{"type":"minecraft:offset","x":8,"y":-2,"z":0}]},
                  {"feature":{"type":"minecraft:block_column","layers":[{"height":2,"provider":"stem"}],
                    "direction":"up","allowed_placement":{"type":"minecraft:replaceable"}},"placement":[]}
                ]}
                """);
        f.put("test/worldgen/placed_feature/combo", """
                {"feature":"test:combo","placement":[
                  {"type":"minecraft:biome"},
                  {"type":"minecraft:fixed_placement","positions":[[4,11,4]]},
                  {"type":"minecraft:surface_relative_threshold_filter","heightmap":"OCEAN_FLOOR_WG","min_inclusive":-2,"max_inclusive":2}
                ]}
                """);
        f.put("test/worldgen/feature/tagged", "{\"type\":\"minecraft:simple_block\",\"state\":\"tag_block\"}");
        f.put("test/worldgen/placed_feature/inline", """
                {"feature":{"type":"minecraft:sequence","features":[
                    {"feature":{"type":"minecraft:random_selector","features":[{"chance":0,"feature":"test:leaf"}],
                        "default":{"feature":{"type":"minecraft:weighted_random_selector","features":[
                            {"weight":1,"data":{"feature":"test:tagged","placement":[{"type":"minecraft:offset","x":1,"y":0,"z":0}]}}
                        ]},"placement":[]}},"placement":[]},
                    {"feature":{"type":"minecraft:weighted_random_selector","features":[]},"placement":[]},
                    "test:leaf"
                ]},"placement":[{"type":"minecraft:fixed_placement","positions":[[7,15,8]]}]}
                """);
        f.put("test/worldgen/placed_feature/tagged", """
                {"feature":"test:tagged","placement":[
                  {"type":"minecraft:fixed_placement","positions":[[1,10,1]]},
                  {"type":"minecraft:block_predicate_filter","predicate":{"type":"minecraft:matching_block_tag","tag":"#test:special"}}
                ]}
                """);
        f.put("test/tags/worldgen/placed_feature/decoration", """
                {"values":["test:combo","test:inline"]}
                """);
        f.put("minecraft/worldgen/biome/the_end", "{\"carvers\":[],\"has_precipitation\":false,\"temperature\":0.5,\"downfall\":0.5,\"effects\":{\"water_color\":\"#3f76e4\"},\"features\":[\"#test:decoration\"]}");
        var saved = loader.capture(f.packs(), DIM);
        var snap = loader.restore(123, WorldgenRandom.Algorithm.LEGACY, saved);
        var gen = snap.createGenerator(DIM, states, palette, -64);
        var proto = ProtoChunk.generate(gen, 123, 0, 0, states, NO_TAGS);
        var placements = snap.lookup().registryOrThrow(WorldgenRegistries.PLACED.key());
        var combo = Identifier.parse("test:combo");
        var settings = snap.lookup().registryOrThrow(WorldgenRegistries.BIOME.key())
                .getValueOrThrow(Identifier.parse("the_end")).getGenerationSettings();
        assertEquals(Identifier.parse("test:decoration"), settings.features().getFirst().unwrapKey().orElseThrow().location());
        assertTrue(settings.hasFeature(placements.getValueOrThrow(combo)));
        assertFalse(settings.hasFeature(placements.getValueOrThrow(Identifier.parse("test:leaf"))));
        assertSame(snap.lookup().registryOrThrow(WorldgenRegistries.FEATURE.key()).get(combo).orElseThrow(),
                placements.getValueOrThrow(combo).feature());
        assertTrue(placements.getValueOrThrow(Identifier.parse("test:inline")).feature().unwrapKey().isEmpty());
        assertEquals("tag_block", proto.getBlockState(8, 15, 8));
        assertEquals("air", proto.getBlockState(7, 15, 8), "Sequence must stop after failed selection");
        var nested = placements.getValueOrThrow(Identifier.parse("test:inline")).getFeatures().toList();
        assertEquals(7, nested.size());
        var leaf = placements.getValueOrThrow(Identifier.parse("test:leaf")).feature();
        assertSame(leaf, nested.get(2));
        assertSame(leaf, nested.get(6));
        assertEquals("gem", proto.getBlockState(4, 11, 4));
        assertEquals("moss", proto.getBlockState(3, 10, 4));

        f.put("test/worldgen/feature/leaf", """
                {"type":"minecraft:sequence","features":["test:combo"]}
                """);
        var cyclic = loader.capture(f.packs(), DIM);
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> loader.restore(123, WorldgenRandom.Algorithm.LEGACY, cyclic)).getMessage().contains("Feature cycle"));
        f.put("test/worldgen/placed_feature/inline", """
                {"feature":"test:missing","placement":[]}
                """);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> loader.capture(f.packs(), DIM))
                .getMessage().contains("test:missing"));
    }

    @Test
    void structurePoolsProcessorsExclusionAndBeardifierModes() throws Exception {
        var states = List.of("air", "rock", "water", "lava", "brick", "cracked", "guard");
        var palette = new ChunkTerrainBuilder.Palette<>("air", "water", "lava", "rock",
                s -> !s.equals("air") && !s.equals("water") && !s.equals("lava"), s -> false);
        var loader = new WorldgenPacks<String>(Identifier::getPath,
                org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes::new);
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 32, 0, 32, true);
        f.source("{\"type\":\"fixed\",\"biome\":\"the_end\"}");
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"block","result_state":"rock"},
                 "noise_router":{"chunk_surface_level":6,"continents":0,"depth":0,"erosion":0,
                 "final_density":1,"ridges":0,"temperature":0,"vegetation":0}}
                """);
        f.put("test/fish/worldgen/template/room", "{\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"state\":\"brick\"}]}");
        f.put("test/worldgen/processor_list/local", """
                {"processors":[
                  {"processor_type":"minecraft:rule","rules":[{"input_predicate":{"predicate_type":"minecraft:block_match","block":"brick"},"output_state":"cracked"}]},
                  {"processor_type":"minecraft:protected_blocks","value":["guard"]},
                  {"processor_type":"minecraft:block_rot","integrity":1.0}
                ]}
                """);
        f.put("test/worldgen/processor_list/empty", "{\"processors\":[{\"processor_type\":\"minecraft:nop\"}]}");
        f.put("test/worldgen/template_pool/start", """
                {"elements":[
                  {"weight":1,"element":{"element_type":"minecraft:single_pool_element","location":"test:room","projection":"terrain_matching","processors":"test:local"}}
                ]}
                """);
        f.put("test/worldgen/structure/s", """
                {"start_pool":"test:start","processors":"test:empty","size":0,"step":0,"terrain_adaptation":"beard_box"}
                """);
        f.put("test/worldgen/structure_set/anchor", """
                {"structures":[{"structure":"test:s","weight":1}],"placement":{"type":"minecraft:dimension_origin"}}
                """);
        f.put("test/worldgen/structure_set/excluded", """
                {"structures":[{"structure":"test:s","weight":1}],"placement":{"type":"minecraft:dimension_origin","exclusion_zone":{"other_set":"test:anchor","chunk_count":1}}}
                """);
        var saved = loader.capture(f.packs(), DIM);
        var snap = loader.restore(99, WorldgenRandom.Algorithm.LEGACY, saved);
        assertTrue(snap.structureSets().get(Identifier.parse("test:anchor")).placement().isStructureChunk(99, 0, 0));
        assertFalse(snap.structureSets().get(Identifier.parse("test:excluded")).placement().isStructureChunk(99, 0, 0));

        // Verify terrain_matching + local rule processor + protected_blocks on MemoryRegion
        var region = new MemoryRegion<>(new HeightRange(0, 32), 0, 0, 0, 0, states);
        for (int y = 0; y < 7; y++) region.set(3, y, 3, "rock");
        var piece = new StructureTemplate.Piece<>(
                List.of(new StructureTemplate.Block<>(new Feature.Pos(3, 2, 3), "brick")),
                List.of(), new BoundingBox(3, 2, 3, 3, 2, 3), "test:room", "test:start", true, List.of());
        var start = new StructureStart<>("test:s", 0, 0, 0, TerrainAdjustment.BEARD_BOX, List.of(piece), List.of(
                (pos, st) -> st.equals("brick") ? "cracked" : st));
        start.placeInChunk(region, 0, 0);
        assertEquals("cracked", region.get(3, 7, 3));

        // Verify Beardifier BURY, BEARD_BOX, ENCAPSULATE sampleVolume == sampleValue
        var rigidPiece = new StructureTemplate.Piece<>(
                List.of(new StructureTemplate.Block<>(new Feature.Pos(3, 2, 3), "brick")),
                List.of(), new BoundingBox(3, 2, 3, 3, 2, 3), "test:room", "test:start", false, List.of());
        for (var mode : List.of(TerrainAdjustment.BURY, TerrainAdjustment.BEARD_BOX, TerrainAdjustment.ENCAPSULATE)) {
            var s = new StructureStart<>("test:m", 0, 0, 0, mode, List.of(rigidPiece), List.of());
            var beard = new Beardifier(List.of(s));
            var vol = new net.minecraft.world.level.levelgen.densityfunction.DensityVolume(10, 12, 10, 0, 0, 0);
            float[] batched = beard.sampleVolume(vol);
            boolean anyNonZero = false;
            for (int x = 0; x < 10; x++) for (int z = 0; z < 10; z++) for (int y = 0; y < 12; y++) {
                float expected = beard.sampleValue(x, y, z);
                assertEquals(Float.floatToRawIntBits(expected), Float.floatToRawIntBits(batched[vol.index(x, y, z)]), mode.toString());
                if (expected != 0f) anyNonZero = true;
            }
            assertTrue(anyNonZero, "Expected non-zero beardifier for " + mode);
        }
    }
}
