package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.mojang.serialization.*;
import java.nio.file.Path;
import java.util.*;
import java.util.function.*;
import net.minecraft.NBTTagCompound;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.CarverOutput;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.util.RandomSource;
import net.minecraft.core.Registry;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.placement.*;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.BiomeSourceBindingTest.*;

class WorldgenTypeTest {
    @TempDir Path data;
    record Density() implements DensitySampler {
        public float sampleValue(int x,int y,int z) { return 1; }
    }
    record Condition() implements MaterialCondition {
        static final MapCodec<Condition> CODEC = MapCodec.unit(new Condition());
        public MapCodec<Condition> codec() { return CODEC; }
        public Predicate<MaterialRules.Context> compile() { return c -> true; }
    }
    record Cave() implements WorldCarver {
        static final MapCodec<Cave> CODEC = MapCodec.unit(new Cave());
        public MapCodec<Cave> codec() { return CODEC; }
        @Override public boolean isStartChunk(RandomSource random) { return true; }
        @Override public boolean carve(VerticalAnchor.Context context, RandomSource random,
                ChunkPos target, ChunkPos source, CarverOutput out) {
            if (!source.equals(target)) return false;
            out.carve(8, 8, 8);
            return true;
        }
    }
    record Plant() implements FeatureTypes.Definition<String> {
        static final MapCodec<Plant> CODEC = MapCodec.unit(new Plant());
        public MapCodec<Plant> codec() { return CODEC; }
        public Feature<String> compile(Function<Identifier,String> states) { return (w,r,p) -> true; }
    }
    record Offset() implements net.minecraft.world.level.levelgen.placement.RepeatingPlacement {
        static final MapCodec<Offset> CODEC = MapCodec.unit(new Offset());
        public MapCodec<Offset> codec() { return CODEC; }
        public int count(RandomSource random, net.minecraft.core.BlockPos origin) { return 1; }
    }
    record Replace() implements StructureProcessorTypes.Definition<String> {
        static final MapCodec<Replace> CODEC = MapCodec.unit(new Replace());
        public MapCodec<Replace> codec() { return CODEC; }
        public StructureTemplate.Processor<String> compile(Function<Identifier,String> states) { return (p,s) -> "water"; }
    }
    record Origin() implements WorldgenTypes.Placement {
        static final MapCodec<Origin> CODEC = MapCodec.unit(new Origin());
        public MapCodec<Origin> codec() { return CODEC; }
        public StructurePlacement compile(long seed) { return StructurePlacement.dimensionOrigin(); }
    }
    record Flat(int y) implements WorldgenTypes.Generator<String> {
        static final MapCodec<Flat> CODEC = Codec.intRange(0,31).fieldOf("y").xmap(Flat::new,Flat::y);
        public MapCodec<Flat> codec() { return CODEC; }
        public ChunkGenerator<String,Identifier,NBTTagCompound> compile(WorldgenTypes.Context<String> c) {
            return new ChunkGenerator<>() {
                public HeightRange getHeightAccessor() { return c.physical(); }
                public HeightRange getHeightAccessorForGeneration() { return c.generation(); }
                public Set<Identifier> possibleBiomes() { return c.biomes().possibleBiomes(); }
                public Identifier getNoiseBiome(int x,int y,int z) { return possibleBiomes().iterator().next(); }
                public void buildTerrain(int x,int z,ChunkAccess<String,NBTTagCompound> out) {
                    out.setBlockState(0,y,0,"rock");
                }
            };
        }
    }

    @Test void freezeAndRollback() throws Exception {
        var types = new WorldgenTypes<String>();
        Registry.register(WorldgenTypeRegistries.CARVER_TYPE, DIM, Cave.CODEC);
        Registry.register(WorldgenTypeRegistries.PLACEMENT_MODIFIER_TYPE, DIM, Offset.CODEC);
        var registrations = List.<Runnable>of(
                () -> types.densities.register(DIM,Density.class,MapCodec.unit(new Density())),
                () -> types.biomes.register(DIM,TestSource.CODEC),
                () -> types.conditions.register(DIM,Condition.CODEC),
                () -> types.features.register(DIM,Plant.CODEC),
                () -> types.processors.register(DIM,Replace.CODEC),
                () -> types.placements.register(DIM,Origin.CODEC),
                () -> types.generators.register(DIM,Flat.CODEC));
        for (var register : registrations) {
            register.run();
            assertThrows(IllegalArgumentException.class,register::run);
        }
        var template = new StructureTemplate<>(List.of(new StructureTemplate.Block<>(new Feature.Pos(0,-1,0),"rock")),List.of());
        var loader = new WorldgenPacks<String>(Identifier::getPath,Map.of(DIM,template),types);
        for (var register : registrations) assertThrows(IllegalStateException.class,register::run);
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(0,32,0,32,true);
        var resources = new LinkedHashMap<String,String>();
        String node = "{\"type\":\"test:demo\"}";
        resources.put("test/dimension/demo","""
                {"type":"test:demo","generator":{"type":"test:demo","config":{"y":5},"settings":"test:demo",
                 "biome_source":{"type":"test:demo","biome":"the_end"}}}
                """);
        resources.put("test/dimension/other","""
                {"type":"test:demo","generator":{"type":"minecraft:noise",
                 "settings":"test:demo","biome_source":{"type":"fixed","biome":"the_end"}}}
                """);
        resources.put("test/worldgen/noise_settings/demo","""
                {"noise":{"min_y":0,"height":32},"sea_level":0,
                 "material_rule":{"type":"condition","if_true":{"type":"test:demo"},"then_run":{"type":"block","result_state":"rock"}},
                 "noise_router":{"chunk_surface_level":0,"continents":0,"depth":0,"erosion":0,
                 "final_density":{"type":"test:demo"},"ridges":0,"temperature":0,"vegetation":0}}
                """);
        resources.put("test/worldgen/carver/demo",node);
        resources.put("test/worldgen/feature/demo",node);
        resources.put("test/worldgen/placed_feature/demo","""
                {"feature":"test:demo","placement":[{"type":"test:demo"}]}
                """);
        resources.put("test/worldgen/processor_list/demo","""
                {"processors":[{"processor_type":"test:demo"}]}
                """);
        resources.put("test/worldgen/template_pool/demo","{\"templates\":[\"test:demo\"]}");
        resources.put("test/worldgen/structure/demo","""
                {"start_pool":"test:demo","processors":"test:demo","size":0,"step":0}
                """);
        resources.put("test/worldgen/structure_set/demo","""
                {"structures":[{"structure":"test:demo","weight":1}],"placement":{"type":"test:demo"}}
                """);
        resources.put("minecraft/worldgen/biome/the_end","""
                {"has_precipitation":false,"temperature":0.5,"downfall":0.5,"effects":{"water_color":"#3f76e4"},
                 "features":[["test:demo"]],"carvers":["test:demo"]}
                """);
        for (var e : resources.entrySet()) f.put(e.getKey(),e.getValue());
        try (var session = loader.session(42,WorldgenRandom.Algorithm.LEGACY)) {
            var loaded = session.load(f.packs(),l -> {});
            var snapshot = loaded.snapshot();
            assertTrue(org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.WorldgenPipeline.createCarvingMask(
                    42, ChunkPos.ZERO, new VerticalAnchor.Context(0,32,0),
                    new org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange(0,32), snapshot.carvers((x,y,z) ->
                    Identifier.parse("the_end"))).getColumn(8,8).isCarved(8));
            assertTrue(snapshot.structures(DIM).isEmpty());
            assertTrue(snapshot.structures().getFirst().placement().isStructureChunk(42,0,0));
            var other = Identifier.parse("test:other");
            assertEquals(1,snapshot.structures(other).size());
            var noise = snapshot.createGenerator(other,STATES,PALETTE,-64);
            var start = noise.createStructures(0,0).getFirst();
            assertEquals("test:other",start.dimension());
            assertEquals("test:demo",start.pieces().getFirst().pool());
            var generator = snapshot.createGenerator(DIM,STATES,PALETTE,-64);
            var proto = ProtoChunk.generate(generator,42,0,0,STATES,new ProtoChunk.Tags<NBTTagCompound>() {
                public NBTTagCompound copy(NBTTagCompound tag) { throw new AssertionError(); }
                public Feature.Pos position(NBTTagCompound tag) { throw new AssertionError(); }
            });
            assertEquals("rock",proto.getBlockState(0,5,0));
            for (var bad : List.of(
                    resources.get("test/dimension/demo").replace("\"y\":5","\"y\":-1"),
                    resources.get("test/dimension/demo").replace("\"type\":\"test:demo\",\"config\"","\"type\":\"test:missing\",\"config\""),
                    resources.get("test/dimension/other").replace("\"settings\":\"test:demo\"","\"settings\":\"test:missing\""))) {
                f.put("test/dimension/demo",bad);
                assertThrows(IllegalArgumentException.class,() -> session.load(f.packs(),l -> {}));
                assertSame(loaded,session.current());
            }
            f.put("test/dimension/demo",resources.get("test/dimension/demo"));
            for (var e : resources.entrySet()) {
                var invalid = e.getValue().replace("test:demo","test:missing");
                f.put(e.getKey(),invalid);
                assertThrows(IllegalArgumentException.class,() -> session.load(f.packs(),l -> {}),e.getKey());
                assertSame(loaded,session.current());
                f.put(e.getKey(),e.getValue());
            }
        }
    }

    @Test void savedFlatLayersUseAbsoluteGenerationHeight() throws Exception {
        var f = new BiomeSourceBindingTest();
        f.data = data;
        f.prepare(-64,128,-32,32,true);
        java.nio.file.Files.delete(data.resolve("test/worldgen/noise_settings/demo.json"));
        var flat = """
                {"type":"test:demo","generator":{"type":"minecraft:flat","settings":{"layers":[{"block":"rock","height":2},{"block":"water","height":1}],"biome":"minecraft:the_end","structure_overrides":[]}}}
                """;
        f.put("test/dimension/demo",flat);
        var saved = f.loader.capture(f.packs(),DIM);
        f.put("test/dimension/demo",flat.replace(":2}",":128}"));
        var invalid = f.loader.capture(f.packs(),DIM);
        assertThrows(IllegalArgumentException.class,() -> f.loader.restore(42,WorldgenRandom.Algorithm.LEGACY,invalid));
        var generator = f.loader.restore(42,WorldgenRandom.Algorithm.LEGACY,saved).createGenerator(DIM,STATES,PALETTE,-64);
        var proto = ProtoChunk.generate(generator,42,0,0,STATES,new ProtoChunk.Tags<NBTTagCompound>() {
            public NBTTagCompound copy(NBTTagCompound tag) { throw new AssertionError(); }
            public Feature.Pos position(NBTTagCompound tag) { throw new AssertionError(); }
        });
        assertEquals("rock",proto.getBlockState(0,-64,0));
        assertEquals("rock",proto.getBlockState(15,-63,15));
        assertEquals("water",proto.getBlockState(7,-62,4));
        assertEquals("air",proto.getBlockState(0,-61,0));
    }
}
