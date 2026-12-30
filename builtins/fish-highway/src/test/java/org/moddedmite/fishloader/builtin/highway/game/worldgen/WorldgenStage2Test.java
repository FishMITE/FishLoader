package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import net.minecraft.NBTTagCompound;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.CarverOutput;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.util.RandomSource;
import net.minecraft.core.Registry;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeatureTypes;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.BiomeSourceBindingTest.*;

class WorldgenStage2Test {
    @TempDir Path data;

    record TwoArgDensity(float value) implements DensitySampler {
        static final MapCodec<TwoArgDensity> CODEC = Codec.FLOAT.fieldOf("v").xmap(TwoArgDensity::new, TwoArgDensity::value);
        @Override public float sampleValue(int x, int y, int z) { return value; }
    }

    record DummyCondition() implements MaterialCondition {
        static final MapCodec<DummyCondition> CODEC = MapCodec.unit(new DummyCondition());
        @Override public MapCodec<DummyCondition> codec() { return CODEC; }
        @Override public java.util.function.Predicate<MaterialRules.Context> compile() { return c -> true; }
    }

    record DummyCarver() implements WorldCarver {
        static final MapCodec<DummyCarver> CODEC = MapCodec.unit(new DummyCarver());
        @Override public MapCodec<DummyCarver> codec() { return CODEC; }
        @Override public boolean isStartChunk(RandomSource random) { return true; }
        @Override public boolean carve(VerticalAnchor.Context context, RandomSource random,
                ChunkPos target, ChunkPos source, CarverOutput out) {
            if (!source.equals(target)) return false;
            out.carve(8, 8, 8);
            return true;
        }
    }

    record DummyFeature() implements FeatureTypes.Definition<String> {
        static final MapCodec<DummyFeature> CODEC = MapCodec.unit(new DummyFeature());
        @Override public MapCodec<DummyFeature> codec() { return CODEC; }
        @Override public Feature<String> compile(Function<Identifier, String> states) { return (w, r, p) -> false; }
    }

    record DummyModifier() implements net.minecraft.world.level.levelgen.placement.RepeatingPlacement {
        static final MapCodec<DummyModifier> CODEC = MapCodec.unit(new DummyModifier());
        @Override public MapCodec<DummyModifier> codec() { return CODEC; }
        @Override public int count(RandomSource random, net.minecraft.core.BlockPos origin) { return 1; }
    }

    record DummyProcessor() implements StructureProcessorTypes.Definition<String> {
        static final MapCodec<DummyProcessor> CODEC = MapCodec.unit(new DummyProcessor());
        @Override public MapCodec<DummyProcessor> codec() { return CODEC; }
        @Override public StructureTemplate.Processor<String> compile(Function<Identifier, String> states) { return (p, s) -> s; }
    }

    record DummyPlacement() implements WorldgenTypes.Placement {
        static final MapCodec<DummyPlacement> CODEC = MapCodec.unit(new DummyPlacement());
        @Override public MapCodec<DummyPlacement> codec() { return CODEC; }
        @Override public StructurePlacement compile(long seed) { return StructurePlacement.origin(); }
    }

    record DummyGen() implements WorldgenTypes.Generator<String> {
        static final MapCodec<DummyGen> CODEC = MapCodec.unit(new DummyGen());
        @Override public MapCodec<DummyGen> codec() { return CODEC; }
        @Override public ChunkGenerator<String, Identifier, NBTTagCompound> compile(WorldgenTypes.Context<String> c) {
            return new ChunkGenerator<>() {
                @Override public HeightRange getHeightAccessor() { return c.physical(); }
                @Override public HeightRange getHeightAccessorForGeneration() { return c.generation(); }
                @Override public Set<Identifier> possibleBiomes() { return c.biomes().possibleBiomes(); }
                @Override public Identifier getNoiseBiome(int x, int y, int z) { return possibleBiomes().iterator().next(); }
                @Override public void buildTerrain(int x, int z, ChunkAccess<String, NBTTagCompound> out) {}
            };
        }
    }

    @Test
    void densityTypesTwoArgRegistrationSurvivesForRangeAndLibrary() {
        var types = new DensityTypes();
        types.register(Identifier.parse("test:const_v"), TwoArgDensity.CODEC);
        var scoped = types.forRange(new net.minecraft.world.level.levelgen.VerticalAnchor.Context(0, 64, 30));
        assertTrue(scoped.supports(Identifier.parse("test:const_v")));
        assertFalse(scoped.supports(Identifier.parse("test:unknown")));
        var lib = new DensityLibrary(scoped);
        var snap = lib.reload(List.of(new DensityLibrary.Source(
                Identifier.parse("test:fn"), "test", JsonParser.parseString("{\"type\":\"test:const_v\",\"v\":2.5}"))));
        assertEquals(2.5f, snap.get(Identifier.parse("test:fn")).sampleValue(1, 2, 3));
        assertFalse(scoped.canEncode(new TwoArgDensity(2.5f)));
    }

    @Test
    void findMissingCodecDetectsAllNineCategories() throws Exception {
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 32, 0, 32, true);
        f.put("test/dimension/demo", """
                {"type":"test:demo","structure_sets":["test:demo"],"generator":{"type":"test:gen",
                 "settings":"test:demo","biome_source":{"type":"test:bs","biome":"the_end"}}}
                """);
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"condition","if_true":{"type":"test:cond"},"then_run":{"type":"block","result_state":"rock"}},
                 "noise_router":{"chunk_surface_level":0,"continents":0,"depth":0,"erosion":0,
                 "final_density":{"type":"test:df","v":1},"ridges":0,"temperature":0,"vegetation":0}}
                """);
        f.put("test/worldgen/carver/demo", "{\"type\":\"test:carver\"}");
        f.put("test/worldgen/feature/demo", "{\"type\":\"test:feat\"}");
        String customPlacement = """
                {"feature":"test:demo","placement":[{"type":"minecraft:randomly_selected","placements":[{"type":"test:mod"}]}]}
                """;
        f.put("test/worldgen/placed_feature/demo", "{\"feature\":\"test:demo\",\"placement\":[]}");
        f.put("test/worldgen/processor_list/demo", "{\"processors\":[{\"processor_type\":\"test:proc\"}]}");
        f.put("test/worldgen/fish_template/demo", "{\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"state\":\"rock\"}]}");
        f.put("test/worldgen/template_pool/demo", "{\"templates\":[\"test:demo\"]}");
        f.put("test/worldgen/structure/demo", "{\"start_pool\":\"test:demo\",\"processors\":\"test:demo\",\"size\":0,\"step\":0}");
        f.put("test/worldgen/structure_set/demo", "{\"structures\":[{\"structure\":\"test:demo\",\"weight\":1}],\"placement\":{\"type\":\"test:place\"}}");
        f.put("minecraft/worldgen/biome/the_end", "{\"has_precipitation\":false,\"temperature\":0.5,\"downfall\":0.5,\"effects\":{\"water_color\":\"#3f76e4\"},\"features\":[[\"test:demo\"]],\"carvers\":[\"test:demo\"]}");

        var invalid = assertThrows(IllegalArgumentException.class, () -> f.loader.capture(f.packs(), DIM));
        assertTrue(invalid.getMessage().contains("test:carver"));
        // Simulate reopening a pack saved while the custom type was still installed.
        f.put("test/worldgen/carver/demo", """
                {"type":"minecraft:cave","probability":1,"y":{"absolute":8},"count":1,"thickness":2,
                 "room_vertical_radius_multiplier":1,"horizontal_radius_multiplier":1,
                 "vertical_radius_multiplier":1,"floor_level":-1}
                """);
        var baseline = f.loader.capture(f.packs(), DIM);
        var tables = new TreeMap<>(baseline.registries());
        tables.put(WorldgenRegistries.CARVER.key().identifier(), Map.of(DIM,
                new WorldgenRegistries.Node(JsonParser.parseString("{\"type\":\"test:carver\"}"))));
        tables.put(WorldgenRegistries.PLACED.key().identifier(), Map.of(DIM,
                new WorldgenRegistries.Node(JsonParser.parseString(customPlacement))));
        var saved = new WorldgenPacks.SavedPack(tables, baseline.templates(), baseline.maps(),
                baseline.biomeModifiers(), baseline.tags());
        var steps = new ArrayList<Runnable>();
        var t = new WorldgenTypes<String>();
        steps.add(() -> t.generators.register(Identifier.parse("test:gen"), DummyGen.CODEC));
        steps.add(() -> t.biomes.register(Identifier.parse("test:bs"), TestSource.CODEC));
        steps.add(() -> t.densities.register(Identifier.parse("test:df"), TwoArgDensity.CODEC));
        steps.add(() -> t.conditions.register(Identifier.parse("test:cond"), DummyCondition.CODEC));
        steps.add(() -> Registry.register(WorldgenTypeRegistries.CARVER_TYPE, Identifier.parse("test:carver"), DummyCarver.CODEC));
        steps.add(() -> t.features.register(Identifier.parse("test:feat"), DummyFeature.CODEC));
        steps.add(() -> Registry.register(WorldgenTypeRegistries.PLACEMENT_MODIFIER_TYPE, Identifier.parse("test:mod"), DummyModifier.CODEC));
        steps.add(() -> t.processors.register(Identifier.parse("test:proc"), DummyProcessor.CODEC));
        steps.add(() -> t.placements.register(Identifier.parse("test:place"), DummyPlacement.CODEC));

        var seen = new LinkedHashSet<String>();
        for (var step : steps) {
            var miss = WorldgenPacks.findMissingCodec(saved, t);
            assertTrue(miss.isPresent(), "Expected missing codec before step " + seen.size());
            assertTrue(seen.add(miss.get()), "Duplicate missing codec reported: " + miss.get());
            step.run();
        }
        assertEquals(9, seen.size());
        assertTrue(WorldgenPacks.findMissingCodec(saved, t).isEmpty());
        var inline = JsonParser.parseString("""
                {"carvers":{"type":"test:missing_cave"},"features":[[{"feature":"test:demo",
                  "placement":[{"type":"test:missing_offset"}]}]]}
                """).getAsJsonObject();
        for (var expected : List.of("carver test:missing_cave", "placement modifier test:missing_offset")) {
            tables.put(WorldgenRegistries.BIOME.key().identifier(), Map.of(DIM, new WorldgenRegistries.Node(inline)));
            var nested = new WorldgenPacks.SavedPack(tables, baseline.templates(), baseline.maps(),
                    baseline.biomeModifiers(), baseline.tags());
            assertEquals(expected, WorldgenPacks.findMissingCodec(nested, t).orElseThrow());
            inline.addProperty("carvers", "#test:caves");
        }
    }

    @Test
    void blockStatePropertiesSupportedInMaterialRulesFeaturesTemplatesAndFlat() throws Exception {
        var states = List.of("air", "rock", "water", "lava", "rock[axis=x]", "water[level=2]", "ore[facing=north]", "log[axis=z]");
        var palette = new net.minecraft.world.level.levelgen.ChunkTerrainBuilder.Palette<>(
                "air", "water", "lava", "rock", s -> s.startsWith("rock") || s.startsWith("log"), s -> false);
        var resolver = (java.util.function.BiFunction<Identifier, Map<String, String>, String>) (id, props) -> {
            if (props.isEmpty()) return id.getPath();
            var sb = new StringBuilder(id.getPath()).append('[');
            props.forEach((k, v) -> sb.append(k).append('=').append(v).append(','));
            sb.setLength(sb.length() - 1);
            return sb.append(']').toString();
        };
        var loader = new WorldgenPacks<String>(Identifier::getPath, Map.of(), new WorldgenTypes<>(), resolver);
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0, 32, 0, 32, true);
        f.put("test/dimension/demo", """
                {"type":"test:demo","generator":{"type":"minecraft:flat","settings":"test:demo",
                 "config":{"layers":[
                   {"block":{"id":"rock","properties":{"axis":"x"}},"height":2},
                   {"block":"water","height":1},
                   {"block":{"id":"log","properties":{"axis":"z"}},"height":1}
                 ]},
                 "biome_source":{"type":"fixed","biome":"the_end"}}}
                """);
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "default_fluid":{"id":"water","properties":{"level":"2"}},
                 "material_rule":{"type":"block","result_state":{"id":"rock","properties":{"axis":"x"}}},
                 "noise_router":{"chunk_surface_level":0,"continents":0,"depth":0,"erosion":0,
                 "final_density":1,"ridges":0,"temperature":0,"vegetation":0}}
                """);
        f.put("test/worldgen/feature/ore_prop", """
                {"type":"minecraft:ore","target":{"type":"minecraft:true"},"state":{"id":"ore","properties":{"facing":"north"}},
                 "size":3,"air":{"type":"minecraft:matching_blocks","blocks":"air"}}
                """);
        f.put("test/worldgen/fish_template/tpl_prop", """
                {"blocks":[{"x":0,"y":0,"z":0,"state":{"id":"log","properties":{"axis":"z"}}}]}
                """);
        f.put("test/tags/worldgen/feature/ores", """
                {"values":["test:ore_prop",{"id":"test:absent","required":false}]}
                """);
        var saved = loader.capture(f.packs(), DIM);
        saved = WorldgenPacks.SavedPack.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                WorldgenPacks.SavedPack.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, saved).getOrThrow()).getOrThrow();
        var snap = loader.restore(42, WorldgenRandom.Algorithm.LEGACY, saved);
        var features = snap.lookup().registryOrThrow(WorldgenRegistries.FEATURE.key());
        var ores = net.minecraft.tags.TagKey.create(features.key(), Identifier.parse("test:ores"));
        assertEquals(1, features.getOrThrow(ores).size());
        assertTrue(features.get(Identifier.parse("test:ore_prop")).orElseThrow().is(ores));
        assertEquals(Optional.of("water[level=2]"), snap.settings(DIM).fluid());
        var flat = snap.createGenerator(DIM, states, palette, -64);
        var proto = ProtoChunk.generate(flat, 42, 0, 0, states, new ProtoChunk.Tags<NBTTagCompound>() {
            @Override public NBTTagCompound copy(NBTTagCompound tag) { throw new AssertionError(); }
            @Override public Feature.Pos position(NBTTagCompound tag) { throw new AssertionError(); }
        });
        assertEquals("rock[axis=x]", proto.getBlockState(0, 0, 0));
        assertEquals("rock[axis=x]", proto.getBlockState(5, 1, 5));
        assertEquals("water", proto.getBlockState(2, 2, 2));
        assertEquals("log[axis=z]", proto.getBlockState(3, 3, 3));

        // Reject invalid keys and non-string property values
        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"block","result_state":{"id":"rock","properties":{"axis":123}}},
                 "noise_router":{"chunk_surface_level":0,"continents":0,"depth":0,"erosion":0,
                 "final_density":1,"ridges":0,"temperature":0,"vegetation":0}}
                """);
        assertThrows(IllegalArgumentException.class, () -> loader.capture(f.packs(), DIM));

        f.put("test/worldgen/noise_settings/demo", """
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"block","result_state":{"id":"rock","Extra":true}},
                 "noise_router":{"chunk_surface_level":0,"continents":0,"depth":0,"erosion":0,
                 "final_density":1,"ridges":0,"temperature":0,"vegetation":0}}
                """);
        assertThrows(IllegalArgumentException.class, () -> loader.capture(f.packs(), DIM));
    }
}
