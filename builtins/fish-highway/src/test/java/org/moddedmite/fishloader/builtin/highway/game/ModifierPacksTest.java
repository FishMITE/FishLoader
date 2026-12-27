package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.JsonElement;
import com.mojang.serialization.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.random.RandomGenerator;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.world.*;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ModifierPacksTest {
    @TempDir Path root;
    private final ModifierPacks packs = new ModifierPacks();
    private final Identifier type = Identifier.parse("test:rule");
    private final List<String> calls = new ArrayList<>();
    private static final String INDEX = "neoforge/loot_modifiers/global_loot_modifiers";
    private static final String RULE = "{\"type\":\"test:rule\"}";
    private static final String BIOME = "/neoforge/biome_modifier/ore";
    private static final String STRUCTURE = "/neoforge/structure_modifier/fort";

    record Loot(int priority) implements IGlobalLootModifier {
        public List<Drop> apply(List<Drop> drops, Identifier table, Context context, RandomGenerator random) {
            return drops;
        }
    }

    ModifierPacksTest() {
        var event = packs.event();
        event.registerLoot(type, Codec.INT.fieldOf("priority").xmap(Loot::new, Loot::priority));
        event.registerBiome(type, Codec.STRING.fieldOf("name").xmap(
                name -> (BiomeModifier) (id, phase, builder) -> calls.add(name + phase), ignored -> "test"));
        event.registerStructure(type, MapCodec.unit((StructureModifier)
                (id, phase, builder) -> calls.add(phase.name())));
    }

    private void write(String mod, String path, String json) throws IOException {
        var file = root.resolve(mod).resolve(path + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }

    private ModifierPacks.Snapshot load(String... mods) throws IOException {
        var roots = new LinkedHashMap<String, List<Path>>();
        for (var mod : mods) roots.put(mod, List.of(root.resolve(mod)));
        var provider = HolderLookup.Provider.create();
        var ops = new ConditionalOps<JsonElement>(JsonOps.INSTANCE, provider, new ConditionContext(provider, roots::containsKey));
        packs.load(roots, ops, null);
        return packs.snapshot();
    }

    @Test void phasesAndOverrides() throws IOException {
        for (String mod : List.of("a","b"))
            write(mod, mod + BIOME, "{\"type\":\"test:rule\",\"name\":\"" + mod + "\"}");
        write("a", "a" + STRUCTURE, RULE);
        for (var snapshot : List.of(load("b","a"), load("a","b"))) {
            calls.clear();
            snapshot.modifyBiome(type, null);
            assertEquals(List.of("aBEFORE_EVERYTHING","bBEFORE_EVERYTHING","aADD","bADD","aREMOVE",
                    "bREMOVE","aMODIFY","bMODIFY","aAFTER_EVERYTHING","bAFTER_EVERYTHING"), calls);
            calls.clear();
            snapshot.modifyStructure(type, null);
            assertEquals(List.of("BEFORE_EVERYTHING","ADD","REMOVE","MODIFY","AFTER_EVERYTHING"), calls);
        }
        write("b", "a" + BIOME, "{\"type\":\"neoforge:none\"}");
        write("b", "a" + STRUCTURE, "{\"neoforge:conditions\":[{\"type\":\"neoforge:never\"}],\"type\":\"bad:type\"}");
        var snapshot = load("a","b");
        assertEquals(1, snapshot.biomes().size());
        assertEquals("b:ore", snapshot.biomes().getFirst().id().toString());
        assertTrue(snapshot.structures().isEmpty());
        assertEquals(5, snapshot.sources().size());
        calls.clear();
        var report = new ModifierReport(snapshot);
        var lines = report.query("inspect","a:ore");
        assertTrue(lines.stream().anyMatch(line -> line.contains("overridden")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("disabled")));
        var fort = report.query("inspect","a:fort");
        assertTrue(fort.getFirst().contains("overridden"));
        assertTrue(fort.get(2).contains("condition_false"));
        assertThrows(IllegalArgumentException.class, () -> report.query("inspect","a:absent"));
        assertTrue(calls.isEmpty(), "Inspect must not invoke modifier callbacks");
    }

    @Test void priorityAndLegacyIndex() throws IOException {
        write("a", "a/loot_modifiers/drop", "{\"type\":\"test:rule\",\"priority\":-2147483648}");
        write("b", "b/loot_modifiers/drop", "{\"type\":\"test:rule\",\"priority\":10}");
        assertEquals("b:drop", load("a","b").loot().getFirst().id().toString());
        write("a", INDEX, "{\"entries\":[\"b:drop\",\"a:drop\"]}");
        write("b", INDEX, "{\"entries\":[\"b:drop\"]}");
        assertEquals("a:drop", load("a","b").loot().getFirst().id().toString());
        write("b", INDEX, "{\"replace\":true,\"entries\":[\"b:drop\"]}");
        var previous = load("a","b");
        assertEquals(1, previous.loot().size());
        write("b", INDEX, "{\"entries\":[\"unknown:drop\"]}");
        assertThrows(IOException.class, () -> load("a","b"));
        assertSame(previous, packs.snapshot());
    }

    @Test void atomicFailureAndRegistrationLifetime() throws IOException {
        var event = packs.event();
        assertThrows(IllegalArgumentException.class, () -> event.registerLoot(type, MapCodec.unit(new Loot(0))));
        write("a", "a" + STRUCTURE, RULE);
        var previous = load("a");
        assertThrows(IllegalStateException.class, () -> event.registerLoot(Identifier.parse("a:late"), MapCodec.unit(new Loot(0))));
        write("a", "a/loot_modifiers/drop", "{\"type\":\"test:rule\",\"priority\":7}");
        write("b", "a" + STRUCTURE, "{\"type\":\"bad:type\"}");
        assertTrue(assertThrows(IOException.class, () -> load("a","b")).getMessage().contains("bad:type"));
        assertSame(previous, packs.snapshot());
        assertTrue(previous.loot().isEmpty());
        write("b", "a" + STRUCTURE, RULE);
        assertEquals(1, load("a","b").loot().size());
    }
}
