package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

class ConditionalPacksTest {
    @TempDir Path save;
    private final Path base = Path.of(System.getProperty("fish.test.dimensions")).resolve("data");
    private final WorldgenPacks<String> loader = new WorldgenPacks<>(Identifier::getPath, DensityTypes::new);
    private final ReloadConditions enabled = new ReloadConditions(HolderLookup.Provider.EMPTY, "extra"::equals);
    private final Identifier ridge = Identifier.parse("probe:ridge");

    private Path conditional(String name, String body) throws IOException {
        Path file = save.resolve("data").resolve(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, """
                {"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"extra"}],"neoforge:value":%s}
                """.formatted(body));
    }

    @Test void filterBeforeConflictAndPackPriorityAndKeepLastValidSnapshot() throws IOException {
        var settings = conditional("probe/worldgen/noise_settings/ridge.json", "{\"invalid\":1}");
        conditional("probe/dimension/ridge.json", "{\"type\":\"absent:missing\"}");
        var basePack = new WorldgenPacks.Pack("base", base, 0);
        var same = new WorldgenPacks.Pack("extension", save.resolve("data"), 0);
        var higher = new WorldgenPacks.Pack("override", same.data(), 1);
        try (var session = loader.session(42, WorldgenRandom.Algorithm.LEGACY)) {
            var loaded = session.load(List.of(basePack, same), ignored -> {});
            var key = new WorldgenPacks.Resource(LEVEL_STEM, ridge);
            assertEquals(basePack, loaded.history().get(key).getFirst().pack());
            assertEquals(1, loaded.history().get(key).size());
            assertThrows(IOException.class, () -> session.load(List.of(basePack, same), enabled, ignored -> {}));
            var active = session.load(List.of(basePack, higher), ignored -> {});
            assertEquals(1, active.history().get(new WorldgenPacks.Resource(SETTINGS, ridge)).size());
            assertEquals(basePack, active.history().get(key).getLast().pack());
            assertThrows(IllegalArgumentException.class, () -> session.load(List.of(basePack, higher), enabled, ignored -> {}));
            Files.writeString(settings, """
                    {"neoforge:conditions":[{"type":"unknown:condition"}]}
                    """);
            var error = assertThrows(IllegalArgumentException.class, () -> session.load(List.of(basePack, higher), ignored -> {}));
            for (String part : List.of("override", "probe:ridge", "ridge.json", "unknown:condition"))
                assertTrue(error.getMessage().contains(part), error.getMessage());
            assertSame(active, session.current());
        }
    }

    @Test void filteredDimensionKeepsItsSaveAndRecoversTheSameId() throws IOException {
        conditional("extra/dimension_type/sky.json", Files.readString(base.resolve("probe/dimension_type/sky.json")));
        conditional("extra/dimension/test.json", Files.readString(base.resolve("probe/dimension/ridge.json"))
                .replace("probe:scaled", "extra:sky"));
        var roots = List.of(base.getParent(), save);
        var id = Identifier.parse("extra:test");
        var first = loader.reload(42, WorldgenRandom.Algorithm.LEGACY, roots, enabled);
        var mapping = DimensionIds.bind(save, first, Set.of(2));
        int slot = mapping.get(id);
        var marker = Files.createDirectory(save.resolve("DIM" + slot)).resolve("marker");
        Files.writeString(marker, "saved");
        var manifest = save.resolve("fish-dimensions.tsv");
        var saved = Files.readString(manifest);
        var second = loader.reload(42, WorldgenRandom.Algorithm.LEGACY, roots, ICondition.IContext.EMPTY);
        assertThrows(IOException.class, () -> DimensionIds.bind(save, second, Set.of(2)));
        assertFalse(second.lookup().registryOrThrow(DIMENSION_TYPE.key()).containsKey(Identifier.parse("extra:sky")));
        assertEquals(saved, Files.readString(manifest));
        var third = loader.reload(42, WorldgenRandom.Algorithm.LEGACY, roots, enabled);
        assertEquals(mapping, DimensionIds.bind(save, third, Set.of(2)));
        assertEquals("saved", Files.readString(marker));
    }

    @Test void diagnosticsReportFailuresWithoutPublishingBrokenReloads() throws IOException {
        String property = "fish.debug.highway";
        String previous = System.setProperty(property, "conditions");
        try {
            var file = conditional("extra/dimension/test.json", "{}");
            var snapshot = loader.reload(42, WorldgenRandom.Algorithm.LEGACY, List.of(base.getParent(), save));
            var reports = Path.of("debug/conditions/worldgen");
            assertTrue(Files.readString(reports.resolve("skipped.json")).contains("MOD_NOT_LOADED"));
            assertTrue(Files.readString(reports.resolve("dependencies.json")).contains("mod extra"));
            Files.writeString(file, """
                    {"neoforge:conditions":[{"type":"extra:unknown"}]}
                    """);
            assertThrows(IllegalArgumentException.class, () ->
                    loader.reload(42, WorldgenRandom.Algorithm.LEGACY, List.of(base.getParent(), save)));
            assertSame(snapshot, loader.current());
            String errors = Files.readString(reports.resolve("errors.json"));
            assertTrue(errors.contains("extra:unknown") && errors.contains("extra:test"), errors);
            String skipped = Files.readString(reports.resolve("skipped.json"));
            assertTrue(skipped.contains("probe:basin"), skipped);
            assertFalse(skipped.contains("extra:test"), skipped);
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
    }

    @Test void activeDimensionCannotReferenceFilteredType() throws IOException {
        conditional("extra/dimension_type/sky.json", "{}");
        var file = Files.createDirectories(save.resolve("data/extra/dimension")).resolve("test.json");
        Files.writeString(file, Files.readString(base.resolve("probe/dimension/ridge.json")).replace("probe:scaled", "extra:sky"));
        var error = assertThrows(IllegalArgumentException.class, () ->
                loader.reload(42, WorldgenRandom.Algorithm.LEGACY, List.of(base.getParent(), save)));
        assertTrue(error.getMessage().contains("$.type Missing reference extra:sky"), error.getMessage());
        assertThrows(IllegalStateException.class, loader::current);
    }

    @Test void mapsBelongToOneSessionAndFailuresKeepOldData() throws IOException {
        var cost = net.neoforged.neoforge.registries.datamaps.DataMapType.builder(
                Identifier.parse("probe:cost"), SETTINGS.key(), com.mojang.serialization.Codec.INT).build();
        loader.withDataMap(cost);
        var settings = conditional("probe/data_maps/worldgen/noise_settings/cost.json", "{\"values\":{\"probe:ridge\":42}}");
        var packs = List.of(new WorldgenPacks.Pack("base", base, 0),
                new WorldgenPacks.Pack("extra", save.resolve("data"), 1));
        try (var first = loader.session(1, WorldgenRandom.Algorithm.LEGACY);
             var second = loader.session(2, WorldgenRandom.Algorithm.LEGACY)) {
            var old = first.load(packs, enabled, ignored -> {});
            var other = second.load(packs, ICondition.IContext.EMPTY, ignored -> {});
            assertNull(other.snapshot().lookup().registryOrThrow(SETTINGS.key()).get(ridge).orElseThrow().getData(cost));
            Files.writeString(settings, "{\"values\":{\"probe:missing\":1}}");
            assertThrows(IllegalArgumentException.class, () -> first.load(packs, enabled, ignored -> {}));
            assertSame(old, first.current());
            assertEquals(42, old.snapshot().lookup().registryOrThrow(SETTINGS.key()).get(ridge).orElseThrow().getData(cost));
        }
    }
}
