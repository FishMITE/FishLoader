package org.moddedmite.fishloader.builtin.worldgen.game;

import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.*;
import org.junit.jupiter.api.Test;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class GraphTest {
    static DensityLibrary.Source source(String name, String json) {
        return new DensityLibrary.Source(Identifier.parse(name),name+".json",JsonParser.parseString(json));
    }

    static DensityLibrary.Snapshot graph() {
        return new DensityTypes().build().reload(-77, WorldgenRandom.Algorithm.XOROSHIRO, List.of(
                source("test:cloud","""
                  {"base_octave":-5,"octave_count":4,"amplitude_modifiers":[1,0,1,0.25]}
                  """)), List.of(
                source("test:cached","""
                  {"type":"cache","input":{"type":"add","left":"test:noise","right":"test:ramp"}}
                  """),
                source("test:ramp","""
                  {"type":"gradient","axis":"y","from_coordinate":-4,"to_coordinate":4,"from_value":1,"to_value":-1}
                  """),
                source("test:noise","""
                  {"type":"noise","noise":"test:cloud","xz_scale":1,"y_scale":1}
                  """)));
    }

    @Test void referenceUpscaleAndIslands() {
        var snapshot = graph();
        var volume = new DensityVolume(5,5,3,-5,-6,-4,2,3,3);
        try (var in = new Scanner(getClass().getResourceAsStream("/graph-26.4.1.txt"))) {
            for (int k = 0; k < 5; k++) {
                String mode = in.next();
                var sampler = snapshot.decode(JsonParser.parseString("""
                        {"type":"upscale","input":{"type":"distance_to_point","point":[1,2,-3],"metric":"euclidean"},
                         "x":{"mode":"%1$s","cell_size":4},"y":{"mode":"%1$s","cell_size":5},"z":{"mode":"%1$s","cell_size":3}}
                        """.formatted(mode)));
                var batch = sampler.sampleVolume(volume);
                for (int x = 0; x < 5; x++) for (int z = 0; z < 3; z++) for (int y = 0; y < 5; y++) {
                    int i = volume.index(x,y,z);
                    assertEquals(in.nextInt(), Float.floatToRawIntBits(batch[i]), mode + " at " + i);
                    assertEquals(batch[i], sampler.sampleValue(volume.blockX(x), volume.blockY(y), volume.blockZ(z)));
                }
            }
            var islands = snapshot.decode(JsonParser.parseString("{\"type\":\"end_outer_islands\"}"));
            for (int i = 0; i < 8; i++) {
                assertEquals("island",in.next());
                assertEquals(in.nextInt(),Float.floatToRawIntBits(islands.sampleValue(1937*i,0,1101-i*39)));
            }
        }
    }

    @Test void splitVolumesRouterAndBinding() {
        var data = graph();
        var json = JsonParser.parseString("""
                {"temperature":"test:noise","vegetation":0,"continents":0,"erosion":0,"depth":"test:ramp","ridges":0,
                 "chunk_surface_level":{"type":"find_top_surface","density":"test:ramp","upper_bound":11,"lower_bound":-20,"cell_height":2},
                 "final_density":{"type":"add","left":{"type":"blend_density","input":"test:cached"},"right":{"type":"beardifier"}}}
                """).getAsJsonObject();
        var router = data.router(json);
        assertEquals(-2,router.chunkSurfaceLevel().sampleValue(0,0,0));
        var volume = new DensityVolume(16,32,16,-9,-16,-11);
        var full = router.finalDensity().sampleVolume(volume);
        var uncached = data.bind(new DensityFunctionCompiler(SamplerContext.Inputs.EMPTY,false));
        assertArrayEquals(full,uncached.router(json).finalDensity().sampleVolume(volume));
        float[] reuse = new float[32];
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            router.finalDensity().sampleVolume(new DensityVolume(1,32,1,x-9,-16,z-11),reuse);
            for (int y = 0; y < 32; y++) assertEquals(full[volume.index(x,y,z)],reuse[y]);
        }
        var inputs = new SamplerContext.Inputs((x,y,z)->0, (x,y,z)->1, (x,y,z)->3, (x,y,z,v)->2*v);
        var bound = data.bind(new DensityFunctionCompiler(inputs,true)).router(json);
        assertEquals(2*full[0]+3,bound.finalDensity().sampleValue(-9,-16,-11));
        assertEquals(full[0],router.finalDensity().sampleValue(-9,-16,-11));
        assertArrayEquals(full,data.decode(data.encode(Identifier.parse("test:cached"))).sampleVolume(volume));
    }

    @Test void cacheLifetime() {
        var calls = new AtomicInteger();
        DensityFunction f = (context,x,y,z) -> calls.incrementAndGet();
        var node = f.cached();
        DensityFunction sum = (c,x,y,z) -> node.sampleValue(c,x,y,z) + node.sampleValue(c,x,y,z);
        var sampler = new DensityFunctionCompiler().getSampler(sum);
        assertEquals(2,sampler.sampleValue(1,2,3));
        assertEquals(4,sampler.sampleValue(1,2,3));
        assertEquals(7,new DensityFunctionCompiler(SamplerContext.Inputs.EMPTY,false).getSampler(sum).sampleValue(1,2,3));
    }

    @Test void nestedFailuresAreAtomic() {
        var library = new DensityTypes().build();
        var old = library.reload(List.of(source("test:old","1")));
        for (String invalid : List.of("""
                {"type":"square","input":"test:alias"}
                """, """
                {"type":"noise","noise":"test:missing","xz_scale":1,"y_scale":1}
                """, """
                {"type":"interval_select","input":1,"thresholds":[0,1],"functions":[1,2]}
                """)) {
            var error = assertThrows(IllegalArgumentException.class, () -> library.reload(List.of(
                    source("test:bad",invalid),source("test:alias","\"test:bad\""))));
            assertTrue(error.getMessage().contains("test:bad.json"));
            assertSame(old,library.snapshot());
        }
        assertThrows(IllegalArgumentException.class, () -> library.reload(1,WorldgenRandom.Algorithm.LEGACY,
                List.of(source("test:noise","{\"base_octave\":1,\"amplitude_modifiers\":[1,2]}")),List.of()));
        assertSame(old,library.snapshot());
    }

    @Test void thresholdsAndTransforms() {
        var data = graph();
        var range = data.decode(JsonParser.parseString("""
                {"type":"range_choice","input":"test:ramp","min_inclusive":0,"max_exclusive":0.5,
                 "when_in_range":{"type":"lerp","alpha":0.5,"first":1,"second":5},"when_out_of_range":0}
                """));
        assertEquals(3,range.sampleValue(0,0,0));
        assertEquals(0,range.sampleValue(0,-2,0));
        assertEquals(0,range.sampleValue(0,1,0));
        var select = data.decode(JsonParser.parseString("""
                {"type":"interval_select","input":"test:ramp","thresholds":[0,0.5],"functions":[1,2,3]}
                """));
        assertEquals(3,select.sampleValue(0,-2,0));
        assertEquals(2,select.sampleValue(0,0,0));
        assertEquals(1,select.sampleValue(0,1,0));
        var spline = data.decode(JsonParser.parseString("""
                {"type":"domain_warp","offset_y":-1.9,"input":{"type":"spline","spline":{"coordinate":"test:ramp",
                 "points":[{"location":0,"value":0,"derivative":0},{"location":1,"value":4,"derivative":2}]}}}
                """));
        assertEquals(1.75f,spline.sampleValue(1,-1,2));
    }

    @Test void everyRegisteredTypeMatchesServerCompiler() throws Exception {
        var state = new DensityTypes().build().reload(-77, WorldgenRandom.Algorithm.XOROSHIRO,
                List.of(source("test:node","{\"base_octave\":-3,\"octave_count\":3}")),List.of());
        var names = new HashSet<String>();
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/density-26.4.1.json"), StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                var json = entry.getAsJsonObject();
                String type = json.get("type").getAsString();
                assertTrue(names.add(type),type);
                var bits = json.remove("bits").getAsJsonArray();
                var sampler = state.decode(json);
                int i = 0;
                for (int[] pos : new int[][]{{-17,-4,3},{1,4,-9},{-31,9,2},{4119,-1,-2419}}) {
                    float actual = sampler.sampleValue(pos[0],pos[1],pos[2]);
                    assertEquals(bits.get(i++).getAsInt(),Float.floatToRawIntBits(actual),
                            type + " at " + java.util.Arrays.toString(pos));
                }
            }
        }
        assertEquals(45,names.size());
    }
}
