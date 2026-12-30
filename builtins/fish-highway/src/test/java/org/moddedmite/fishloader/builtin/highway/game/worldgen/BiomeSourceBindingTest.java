package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain.MaterialConditionTypes;

import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes;
import net.minecraft.world.level.levelgen.feature.FeatureTypes;

import java.io.IOException;
import java.util.stream.Stream;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.ProtoChunk;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BiomeSourceBindingTest {
    @TempDir Path data;
    static final Identifier DIM = Identifier.parse("test:demo");
    static final List<String> END = List.of("the_end","end_highlands","end_midlands","small_end_islands","end_barrens");
    static final List<String> STATES = List.of("air","rock","water","lava");
    static final ChunkTerrainBuilder.Palette<String> PALETTE =
            new ChunkTerrainBuilder.Palette<>("air","water","lava","rock","rock"::equals,s -> false);
    final WorldgenPacks<String> loader = new WorldgenPacks<>(Identifier::getPath,DensityTypes::new);
    List<WorldgenPacks.Pack> packs() { return List.of(new WorldgenPacks.Pack("sample",data,0)); }

    void put(String path,String body) throws IOException {
        var file = data.resolve(path+".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file,body);
    }

    void prepare(int min, int height, int noiseMin, int depth, boolean sky) throws IOException {
        for (String key : END) put("minecraft/worldgen/biome/"+key,"{\"carvers\":[],\"features\":[],\"has_precipitation\":false,\"temperature\":0.5,\"downfall\":0.5,\"effects\":{\"water_color\":\"#3f76e4\"}}");
        put("test/dimension_type/demo","""
                {"min_y":%d,"height":%d,"logical_height":%d,"has_skylight":%b,"has_ceiling":false,
                 "coordinate_scale":1,"ambient_light":0}
                """.formatted(min,height,height,sky));
        put("test/worldgen/noise_settings/demo","""
                {"noise":{"min_y":%d,"height":%d},"sea_level":0,
                 "noise_router":{"chunk_surface_level":0,"continents":0,"depth":0,"erosion":0,
                 "final_density":1,"ridges":0,"temperature":0,"vegetation":0}}
                """.formatted(noiseMin,depth));
    }

    void source(String json) throws IOException {
        put("test/dimension/demo","""
                {"type":"test:demo","generator":{"type":"minecraft:noise","settings":"test:demo","biome_source":%s}}
                """.formatted(json));
    }

    static NoiseBasedChunkGenerator<String,Void> bind(WorldgenPacks.Loaded<String> loaded) {
        return new NoiseBasedChunkGenerator<>(loaded.snapshot(),DIM,STATES,PALETTE,-64);
    }

    @Test void generationIsNarrowerThanPhysicalHeight() throws IOException {
        prepare(0,256,0,128,false);
        source("""
                {"type":"fixed","biome":"the_end"}
                """);
        try (var session = loader.session(42,WorldgenRandom.Algorithm.LEGACY)) {
            var loaded = session.load(packs(),BiomeSourceBindingTest::bind);
            var gen = bind(loaded);
            assertFalse(gen.hasSkyLight());
            assertEquals(255,gen.getHeightAccessor().getMaxY());
            assertEquals(128,gen.getGenDepth());
            assertEquals(127,VerticalAnchor.top().resolveY(new VerticalAnchor.Context(gen.getHeightAccessorForGeneration().minY(), gen.getHeightAccessorForGeneration().height(), 0)));
            for (int pass=0;pass<2;pass++) {
                var chunk = ProtoChunk.generate(gen,-1,-1,STATES);
                assertEquals(1-pass,gen.lastGeneration().orElseThrow().computedChunks());
                for (int y=0;y<=255;y++) {
                    assertEquals(y < 128 ? "rock" : "air",chunk.getBlockState(-1,y,-1));
                    assertEquals(Identifier.parse("the_end"),chunk.getBiome(-1,y,-1));
                }
            }
            prepare(0,256,-16,128,false);
            assertThrows(IllegalArgumentException.class,() -> session.load(packs(),BiomeSourceBindingTest::bind));
            assertSame(loaded,session.current());
        }
    }

    @Test void sharedDensityResolvesAnchorsPerGenerationRange() throws IOException {
        prepare(0,256,0,128,true);
        source("""
                {"type":"fixed","biome":"the_end"}
                """);
        put("test/worldgen/density_function/edge","""
                {"type":"gradient","axis":"y","from_coordinate":{"below_top":1},
                 "to_coordinate":{"below_top":0},"from_value":1,"to_value":-1}
                """);
        put("test/worldgen/density_function/coast","""
                {"type":"gradient","axis":"y","from_coordinate":{"relative_to_sea_level":0},
                 "to_coordinate":{"relative_to_sea_level":1},"from_value":1,"to_value":-1}
                """);
        var settings = "test/worldgen/noise_settings/";
        var json = Files.readString(data.resolve(settings+"demo.json"))
                .replace("\"final_density\":1","\"final_density\":\"test:edge\"");
        put(settings+"demo",json);
        var coast = json.replace("test:edge", "test:coast");
        put(settings+"low", coast);
        put(settings+"high", coast.replace("\"sea_level\":0", "\"sea_level\":40"));
        put(settings+"tall",json.replace("\"height\":128","\"height\":256"));
        try (var session = loader.session(42,WorldgenRandom.Algorithm.LEGACY)) {
            var snapshot = session.load(packs(),BiomeSourceBindingTest::bind).snapshot();
            var shortRange = snapshot.settings(DIM).router().finalDensity();
            var tallRange = snapshot.settings(Identifier.parse("test:tall")).router().finalDensity();
            assertEquals(1f,shortRange.sampleValue(0,126,0));
            assertEquals(-1f,shortRange.sampleValue(0,127,0));
            assertEquals(1f,tallRange.sampleValue(0,127,0));
            assertEquals(-1f,tallRange.sampleValue(0,255,0));
            var low = snapshot.settings(Identifier.parse("test:low")).router().finalDensity();
            var high = snapshot.settings(Identifier.parse("test:high")).router().finalDensity();
            assertEquals(-1f, low.sampleValue(0, 1, 0));
            assertEquals(1f, high.sampleValue(0, 1, 0));
            assertEquals(-1f, high.sampleValue(0, 41, 0));
        }
    }

    record TestSource(Identifier biome) implements BiomeLibrary.Definition {
        static final MapCodec<TestSource> CODEC = Identifier.CODEC.fieldOf("biome").xmap(TestSource::new,TestSource::biome);
        public MapCodec<TestSource> codec() { return CODEC; }
        public Stream<Identifier> collectPossibleBiomes() { return Stream.of(biome); }
        public NoiseBiomeResolver<Identifier> createResolver(Climate.Sampler sampler) { return (x,y,z) -> biome; }
    }

    @Test void freezeCustomBiomeSourceBeforeReload() throws IOException {
        prepare(-64,384,-64,384,true);
        var types = new BiomeLibrary.Types();
        assertThrows(IllegalArgumentException.class,() -> types.register(Identifier.parse("fixed"),TestSource.CODEC));
        types.register(DIM,TestSource.CODEC);
        assertThrows(IllegalArgumentException.class,() -> types.register(DIM,TestSource.CODEC));
        var custom = new WorldgenPacks<String>(Identifier::getPath,DensityTypes::new,Map.of(),
                new MaterialConditionTypes(),new FeatureTypes<>(),
                new StructureProcessorTypes<>(),types);
        assertThrows(IllegalStateException.class,() -> types.register(DIM,TestSource.CODEC));
        try (var session = custom.session(42,WorldgenRandom.Algorithm.LEGACY)) {
            source("""
                    {"type":"test:demo","biome":"end_midlands"}
                    """);
            var initial = session.load(packs(),BiomeSourceBindingTest::bind);
            var chunk = ProtoChunk.generate(bind(initial),0,0,STATES);
            assertEquals(Identifier.parse("end_midlands"),chunk.getBiome(0,-64,0));
            for (var json : List.of("""
                    {"type":"test:demo"}
                    ""","""
                    {"type":"test:unknown"}
                    ""","""
                    {"type":"test:demo","biome":"test:missing"}
                    """)) {
                source(json);
                var ex = assertThrows(IllegalArgumentException.class,() -> session.load(packs(),BiomeSourceBindingTest::bind));
                assertTrue(ex.getMessage().contains("$.generator.biome_source"),ex.getMessage());
                assertSame(initial,session.current());
            }
        }
    }

    @Test void allSourcesGenerate() throws IOException {
        prepare(0,256,0,256,true);
        var cases = List.of("""
                {"type":"fixed","biome":"the_end"}
                ""","""
                {"type":"multi_noise","biomes":[{"biome":"the_end","parameters":{"temperature":0,"humidity":0,
                "continentalness":0,"erosion":0,"depth":0,"weirdness":0,"offset":0}}]}
                ""","""
                {"type":"checkerboard","biomes":["the_end","end_midlands","the_end"],"scale":0}
                ""","""
                {"type":"the_end"}
                """);
        try (var session = loader.session(42,WorldgenRandom.Algorithm.LEGACY)) {
            for (int i=0;i<cases.size();i++) {
                source(cases.get(i));
                var loaded = session.load(packs(),BiomeSourceBindingTest::bind);
                var gen = bind(loaded);
                assertEquals(List.of(1,1,2,5).get(i),gen.possibleBiomes().size());
                assertEquals(gen.possibleBiomes(),gen.getBiomeSource().possibleBiomes());
                var snapshot = loaded.snapshot();
                var sampler = snapshot.settings(DIM).router().createClimateSampler();
                var resolver = snapshot.biomes().decode(JsonParser.parseString(cases.get(i)).getAsJsonObject(),sampler);
                var local = gen.getBiomeSource().createResolverForChunk(sampler,-4,0,-4,4,64,4);
                for (int q=-4;q<0;q++) {
                    var sampled = local.getNoiseBiome(q,0,-1);
                    assertTrue(gen.possibleBiomes().contains(sampled));
                    assertEquals(resolver.getNoiseBiome(q,0,-1),sampled);
                }
                if (i==2) assertEquals(Identifier.parse("the_end"),resolver.getNoiseBiome(-1,0,0));
                if (i==3) {
                    assertEquals(Identifier.parse("the_end"),resolver.getNoiseBiome(-256,0,0));
                    assertEquals(Identifier.parse("end_midlands"),resolver.getNoiseBiome(-257,0,0));
                }
                var generated = ProtoChunk.generate(gen,-1,-1,STATES);
                assertTrue(gen.possibleBiomes().contains(generated.getBiome(-16,0,-16)));
                for (int x=-16;x<0;x++) for (int z=-16;z<0;z++) for (int y=0;y<256;y++)
                    assertNotEquals("air",generated.getBlockState(x,y,z));
            }
            var old = session.current();
            for (String name : END) {
                var path = "minecraft/worldgen/biome/"+name;
                Files.delete(data.resolve(path+".json"));
                var error = assertThrows(IllegalArgumentException.class,() -> session.load(packs(),BiomeSourceBindingTest::bind));
                assertTrue(error.getMessage().contains("$.generator.biome_source"));
                assertTrue(error.getMessage().contains("minecraft:"+name));
                assertSame(old,session.current());
                put(path,"{\"carvers\":[],\"features\":[],\"has_precipitation\":false,\"temperature\":0.5,\"downfall\":0.5,\"effects\":{\"water_color\":\"#3f76e4\"}}");
            }
        }
    }
}
