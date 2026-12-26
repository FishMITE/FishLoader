package org.moddedmite.fishloader.builtin.worldgen.game;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.moddedmite.fishloader.builtin.worldgen.api.HeightRange;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.*;
import org.moddedmite.fishloader.builtin.worldgen.game.DensityLibrary.Source;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DensityLibraryTest {
    private static final Identifier A = Identifier.parse("test:a");
    private static final Identifier B = Identifier.parse("test:b");

    private static Source source(Identifier id, String json) {
        return new Source(id, "pack/" + id.getPath() + ".json", JsonParser.parseString(json));
    }

    @Test
    void samplesFromServerAndRoundTrip() throws Exception {
        var library = new DensityTypes().build();
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/gradient-26.4.1.json"), StandardCharsets.UTF_8)) {
            var file = JsonParser.parseReader(reader).getAsJsonObject();
            var origin = file.getAsJsonArray("origin");
            var step = file.getAsJsonArray("step");
            for (Tiling mode : Tiling.values()) {
                var json = file.getAsJsonObject("function").deepCopy();
                String name = mode.name().toLowerCase(java.util.Locale.ROOT);
                if (mode != Tiling.CLAMP_TO_EDGE) json.addProperty("tiling", name);
                var expected = file.getAsJsonObject("samples").getAsJsonArray(name);
                var volume = new DensityVolume(1, expected.size(), 1,
                        origin.get(0).getAsInt(), origin.get(1).getAsInt(), origin.get(2).getAsInt(),
                        step.get(0).getAsInt(), step.get(1).getAsInt(), step.get(2).getAsInt());
                var data = library.reload(List.of(source(A, "\"test:b\""), new Source(B, "gradient", json)));
                var direct = new Gradient(Axis.Y, mode, -4, 4, 1, -1);
                var sampler = data.get(ResourceKey.create(DensityLibrary.DENSITY_FUNCTION, A));
                assertSame(sampler, data.get(B));
                assertSame(sampler, data.decode(JsonParser.parseString("\"test:a\"")));
                assertEquals("test:b", data.encode(A).getAsString());
                assertEquals(direct, data.decode(data.encode(B)));
                var values = sampler.sampleVolume(volume);
                assertArrayEquals(values, data.decode(json).sampleVolume(volume));
                assertArrayEquals(values, direct.sampleColumn(0, 0, new HeightRange(-16, 32)));
                for (int i = 0; i < expected.size(); i++) {
                    assertEquals(expected.get(i).getAsFloat(), values[i], name + " at Y " + (i - 16));
                    assertEquals(values[i], sampler.sampleValue(0, i - 16, 0));
                }
                var chunk = new DensityVolume(16, 32, 16, -16, -16, 0);
                assertArrayEquals(direct.sampleVolume(chunk), sampler.sampleVolume(chunk));
            }
        }
    }

    @Test
    void failuresLeavePreviousSnapshotIntact() {
        var library = new DensityTypes().build();
        var old = library.reload(List.of(source(A, "2.5")));
        var error = assertThrows(IllegalArgumentException.class, () -> library.reload(List.of(
                source(A, "\"test:b\""), source(B, "\"test:a\""))));
        assertTrue(error.getMessage().contains("pack/b.json [test:b] $ via test:a -> test:b"));
        assertTrue(error.getMessage().contains("Cycle back to test:a"));
        var missing = assertThrows(IllegalArgumentException.class,
                () -> library.reload(List.of(source(A, "\"test:b\""))));
        assertTrue(missing.getMessage().contains("test:a -> test:b"));
        assertThrows(IllegalArgumentException.class, () -> library.reload(List.of(source(A, "1"), source(A, "2"))));
        assertSame(old, library.snapshot());
        var updated = library.reload(List.of(source(A, "{\"type\":\"constant\",\"value\":3}")));
        assertEquals(3f, updated.encode(A).getAsFloat());
        assertEquals(2.5f, old.get(A).sampleValue(0, 0, 0));
        assertThrows(UnsupportedOperationException.class, () -> old.keys().clear());
        assertThrows(IllegalArgumentException.class, () -> old.get(ResourceKey.create(
                ResourceKey.createRegistryKey(Identifier.parse("test:foreign")), A)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "[]", "true", "1000001", "\"bad id\"", "{}", "{\"type\":\"test:unknown\"}",
            "{\"type\":\"constant\",\"value\":\"1\"}", "{\"type\":\"gradient\",\"axis\":\"x\"}"})
    void invalidDefinition(String json) {
        var library = new DensityTypes().build();
        var error = assertThrows(IllegalArgumentException.class, () -> library.reload(List.of(source(A, json))));
        assertTrue(error.getMessage().contains("pack/a.json [test:a] $"));
        assertTrue(library.snapshot().keys().isEmpty());
    }

    @Test
    void badGradientFields() {
        var library = new DensityTypes().build();
        for (String change : List.of("\"axis\":\"q\"", "\"tiling\":\"bad\"", "\"from_coordinate\":4",
                "\"from_coordinate\":0.25", "\"to_value\":1000001")) {
            var json = JsonParser.parseString("""
                    {"type":"gradient","axis":"y","from_coordinate":-4,"to_coordinate":4,"from_value":1,"to_value":-1}
                    """).getAsJsonObject();
            var field = JsonParser.parseString("{" + change + "}").getAsJsonObject().entrySet().iterator().next();
            json.add(field.getKey(), field.getValue());
            var error = assertThrows(IllegalArgumentException.class, () -> library.reload(List.of(
                    new Source(A, "gradient.json", json))), change);
            assertTrue(error.getMessage().contains(field.getKey()), error::getMessage);
        }
    }

    record ScaleX(float factor) implements DensitySampler {
        static final MapCodec<ScaleX> CODEC = Codec.FLOAT.fieldOf("factor").xmap(ScaleX::new, ScaleX::factor);
        @Override public float sampleValue(int x, int y, int z) { return factor * x; }
    }

    @Test
    void extensionsAreLocalAndFrozen() {
        var types = new DensityTypes().register(A, ScaleX.class, ScaleX.CODEC);
        assertThrows(IllegalArgumentException.class, () -> types.register(B, ScaleX.class, ScaleX.CODEC));
        var library = types.build();
        var fresh = new DensityTypes();
        var other = fresh.build();
        assertThrows(IllegalStateException.class, () -> fresh.register(A, ScaleX.class, ScaleX.CODEC));
        var definition = source(B, "{\"type\":\"test:a\",\"factor\":4}");
        var snapshot = library.reload(List.of(definition));
        assertThrows(IllegalArgumentException.class, () -> other.reload(List.of(definition)));
        assertEquals(new Constant(1), other.reload(List.of(source(B, "1"))).get(B));
        assertEquals(12f, snapshot.get(B).sampleValue(3, 0, 0));
        assertEquals(definition.json(), snapshot.encode(B));
        definition.json().getAsJsonObject().addProperty("factor", 100);
        assertEquals(new ScaleX(4f), snapshot.decode(snapshot.encode(B)));
    }

    @Test
    void longForwardReferenceChainUsesNoRecursion() {
        var sources = new ArrayList<Source>();
        for (int i = 0; i < 5000; i++) sources.add(source(Identifier.parse("test:" + i), "\"test:" + (i + 1) + "\""));
        sources.add(source(Identifier.parse("test:5000"), "42"));
        var snapshot = new DensityTypes().build().reload(sources);
        assertEquals(new Constant(42), snapshot.get(Identifier.parse("test:0")));
    }
}
