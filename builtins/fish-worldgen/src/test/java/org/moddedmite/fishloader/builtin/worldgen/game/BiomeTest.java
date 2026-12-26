package org.moddedmite.fishloader.builtin.worldgen.game;

import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Constant;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class BiomeTest {
    record Position(int x,int y,int z) {}

    @Test void zoomMatchesServerAcrossFourChunksAndVerticalBoundary() {
        var manager = new BiomeManager<Position>(Position::new,BiomeManager.obfuscateSeed(-77));
        try (var in = new Scanner(getClass().getResourceAsStream("/zoom-26.4.1.txt"))) {
            for (int x = -4; x <= 4; x++) for (int z = -3; z <= 3; z++) for (int y = -19; y <= -12; y++) {
                var expected = new Position(in.nextInt(),in.nextInt(),in.nextInt());
                assertEquals(expected,manager.getBiome(x,y,z),new Position(x,y,z).toString());
            }
            assertFalse(in.hasNext());
        }
    }

    @Test void stitchedSectionsUseOnlyCoarseNeighbors() {
        var count = new AtomicInteger();
        var sections = new HashMap<Position,NoiseBiomeResolver<Position>>();
        NoiseBiomeResolver<Position> lookup = (x,y,z) -> sections.computeIfAbsent(new Position(x>>2,y>>2,z>>2),
                p -> CachedChunkBiomeResolver.noiseSection(p.x,p.y,p.z,(a,b,d) -> {
                    count.incrementAndGet();
                    return new Position(a,b,d);
                })).getNoiseBiome(x,y,z);
        long seed = BiomeManager.obfuscateSeed(-77);
        var manager = new BiomeManager<Position>(Position::new,seed);
        for (int a = -1; a <= 0; a++) for (int d = -1; d <= 0; d++) for (int b = -1; b <= 0; b++) {
            var section = new CachedChunkBiomeResolver<>(a,b,d,lookup,seed).fillSection();
            assertEquals(4096,section.size());
            int index = 0;
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) {
                assertEquals(manager.getBiome(a*16+x,b*16+y,d*16+z),section.get(index++));
            }
        }
        assertEquals(64*64,count.get());
    }

    @Test void parameterTreeMatchesServerAndExhaustiveDistance() {
        var entries = new ArrayList<Pair<Climate.ParameterPoint,Integer>>();
        for (int i = -40; i < 40; i++) entries.add(Pair.of(Climate.parameters(i/32f,0,0,0,i%7/8f,0,0),i));
        var list = new Climate.ParameterList<>(entries);
        try (var in = new Scanner(getClass().getResourceAsStream("/climate-26.4.1.txt"))) {
            for (int i = -100; i <= 100; i++) {
                var target = Climate.target(i/80f,0,0,0,i%3/8f,0);
                int result = list.findValue(target);
                assertEquals(in.nextInt(),result);
                assertEquals(entries.get(list.findValueBruteForce(target)+40).getFirst().fitness(target),
                        entries.get(result+40).getFirst().fitness(target));
            }
        }
        assertEquals(1,Climate.Parameter.span(-1,1).distance(10000));
        var tie = new Climate.ParameterList<>(List.of(Pair.of(Climate.parameters(-1,0,0,0,0,0,0),"a"),
                Pair.of(Climate.parameters(1.0001f,0,0,0,0,0,0),"b")));
        var origin = Climate.target(0,0,0,0,0,0);
        assertEquals("a",tie.findValue(origin));
        assertEquals("b",tie.findValue(Climate.target(1,0,0,0,0,0)));
        assertEquals("b",tie.findValue(origin));
    }

    @Test void namedBiomesSampleInThreeDimensionsWithoutTerrain() {
        var zero = new Constant(0);
        var router = new NoiseRouter(zero,zero,zero,zero,GraphTest.graph().get(Identifier.parse("test:ramp")),zero,
                (x,y,z) -> { throw new AssertionError("surface"); }, (x,y,z) -> { throw new AssertionError("terrain"); });
        var top = Identifier.parse("test:top");
        var bottom = Identifier.parse("test:bottom");
        var settings = Map.of(top,"a",bottom,"b");
        var list = GraphTest.source("test:layers","""
                {"biomes":[
                 {"biome":"test:top","parameters":{"temperature":0,"humidity":0,"continentalness":0,
                   "erosion":0,"depth":[-2,0],"weirdness":0,"offset":0}},
                 {"biome":"test:bottom","parameters":{"temperature":0,"humidity":0,"continentalness":0,
                   "erosion":0,"depth":{"min":0,"max":2},"weirdness":0,"offset":0}}]}
                """);
        var library = new BiomeLibrary<>(settings,List.of(list));
        var json = JsonParser.parseString("{\"type\":\"multi_noise\",\"preset\":\"test:layers\"}").getAsJsonObject();
        var source = library.decode(json,router.createClimateSampler());
        assertEquals(top,source.getNoiseBiome(1,1,1));
        assertEquals(bottom,source.getNoiseBiome(1,-1,1));
        assertEquals("b",library.settings(bottom));
        assertThrows(IllegalArgumentException.class, () -> new BiomeLibrary<>(Map.of(top,"a"),List.of(list)));
        assertThrows(IllegalArgumentException.class, () -> new BiomeLibrary<>(settings,List.of(list,list)));
        assertEquals("b",new CheckerboardColumnBiomeSource<>(List.of("a","b"),0).getNoiseBiome(-1,1,0));
        assertEquals(top,new FixedBiomeSource<>(top).getNoiseBiome(-20,3,9));
        var end = new TheEndBiomeSource<>(1,2,3,4,5,(x,y,z) -> y * 0.0625f);
        assertEquals(1,end.getNoiseBiome(0,0,0));
        assertEquals(3,end.getNoiseBiome(260,1,0));
        assertEquals(2,end.getNoiseBiome(260,2,0));
        assertEquals(4,end.getNoiseBiome(-260,-1,0));
    }
}
