package org.moddedmite.fishloader.builtin.highway.game.reload.modifier;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import com.google.gson.JsonElement;
import com.mojang.serialization.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.common.loot.NeoForgeLootModifiers;
import net.neoforged.neoforge.common.world.*;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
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
    private static final String ADD_TABLE = "{\"type\":\"neoforge:add_table\",\"table\":\"test:extra\"}";
    private static final String BIOME = "/fish/biome_modifier/ore";
    private static final String STRUCTURE = "/fish/structure_modifier/fort";

    ModifierPacksTest() {
        NeoForgeLootModifiers.bootstrap();
        var event = packs.event();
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
        var ops = new ConditionalOps<JsonElement>(JsonOps.INSTANCE, provider, new ReloadConditions(provider, roots::containsKey));
        packs.load(roots, ops, null);
        return packs.snapshot();
    }

    @Test void phasesAndOverrides() throws IOException {
        for (String mod : List.of("a", "b"))
            write(mod, mod + BIOME, "{\"type\":\"test:rule\",\"name\":\"" + mod + "\"}");
        write("a", "a" + STRUCTURE, RULE);
        for (var snapshot : List.of(load("b", "a"), load("a", "b"))) {
            calls.clear();
            snapshot.modifyBiome(type, null);
            assertEquals(List.of("aBEFORE_EVERYTHING", "bBEFORE_EVERYTHING", "aADD", "bADD", "aREMOVE",
                    "bREMOVE", "aMODIFY", "bMODIFY", "aAFTER_EVERYTHING", "bAFTER_EVERYTHING"), calls);
            calls.clear();
            snapshot.modifyStructure(type, null);
            assertEquals(List.of("BEFORE_EVERYTHING", "ADD", "REMOVE", "MODIFY", "AFTER_EVERYTHING"), calls);
        }
        write("b", "a" + BIOME, "{\"type\":\"fish:none\"}");
        write("b", "a" + STRUCTURE, "{\"fish:conditions\":[{\"type\":\"fish:never\"}],\"type\":\"bad:type\"}");
        var snapshot = load("a", "b");
        assertEquals(1, snapshot.biomes().size());
        assertEquals("b:ore", snapshot.biomes().getFirst().id().toString());
        assertTrue(snapshot.structures().isEmpty());
        assertEquals(5, snapshot.sources().size());
        calls.clear();
        var report = new ModifierReport(snapshot);
        var lines = report.query("inspect", "a:ore");
        assertTrue(lines.stream().anyMatch(line -> line.contains("overridden")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("disabled")));
        var fort = report.query("inspect", "a:fort");
        assertTrue(fort.getFirst().contains("overridden"));
        assertTrue(fort.get(2).contains("condition_false"));
        assertThrows(IllegalArgumentException.class, () -> report.query("inspect", "a:absent"));
        assertTrue(calls.isEmpty(), "Inspect must not invoke modifier callbacks");
    }

    @Test void neoForgeGlobalLootModifiersManifest() throws IOException {
        write("a", "a/loot_modifiers/drop", ADD_TABLE);
        write("b", "b/loot_modifiers/drop", ADD_TABLE);
        // Without a neoforge:global_loot_modifiers manifest, no GLMs activate.
        assertTrue(load("a", "b").loot().isEmpty());

        write("a", INDEX, "{\"entries\":[\"b:drop\",\"a:drop\"]}");
        write("b", INDEX, "{\"entries\":[\"b:drop\"]}");
        assertEquals(List.of("a:drop", "b:drop"),
                load("a", "b").loot().stream().map(e -> e.id().toString()).toList());

        write("b", INDEX, "{\"replace\":true,\"entries\":[\"b:drop\"]}");
        var previous = load("a", "b");
        assertEquals(List.of("b:drop"), previous.loot().stream().map(e -> e.id().toString()).toList());

        write("b", INDEX, "{\"entries\":[\"unknown:drop\"]}");
        assertThrows(IOException.class, () -> load("a", "b"));
        assertSame(previous, packs.snapshot());
    }

    @Test void atomicFailure() throws IOException {
        write("a", "a" + STRUCTURE, RULE);
        var previous = load("a");
        write("b", "a" + STRUCTURE, "{\"type\":\"bad:type\"}");
        assertTrue(assertThrows(IOException.class, () -> load("a", "b")).getMessage().contains("bad:type"));
        assertSame(previous, packs.snapshot());
        write("b", "a" + STRUCTURE, RULE);
        assertEquals(1, load("a", "b").structures().size());
    }

    @Test void explainMatchesLootTableIdCondition() throws IOException {
        write("a", INDEX, "{\"entries\":[\"a:direct\",\"a:nested\"]}");
        write("a", "a/loot_modifiers/direct", """
                {
                  "type": "neoforge:add_table",
                  "conditions": [
                    { "condition": "neoforge:loot_table_id", "loot_table_id": "example:blocks/copper_ore" }
                  ],
                  "table": "example:extra"
                }
                """);
        write("a", "a/loot_modifiers/nested", """
                {
                  "type": "neoforge:add_table",
                  "conditions": [
                    {
                      "condition": "minecraft:any_of",
                      "terms": [
                        { "condition": "neoforge:loot_table_id", "loot_table_id": "example:blocks/copper_ore" }
                      ]
                    }
                  ],
                  "table": "example:extra"
                }
                """);
        var snapshot = load("a");
        var report = new ModifierReport(snapshot);
        var lines = report.query("explain", "example:blocks/copper_ore");
        assertTrue(lines.stream().anyMatch(line -> line.contains("a:direct")), "Missing direct match: " + lines);
        assertTrue(lines.stream().anyMatch(line -> line.contains("a:nested")), "Missing nested match: " + lines);
    }

    @Test void preparePropagatesHolderLookup() throws IOException {
        var customKey = net.minecraft.resources.ResourceKey.<String>createRegistryKey(
                Identifier.parse("test:custom_things"));
        var customReg = new net.minecraft.core.MappedRegistry<String>(customKey);
        customReg.register(net.minecraft.resources.ResourceKey.create(customKey, Identifier.parse("test:widget")), "ok", net.minecraft.core.RegistrationInfo.BUILT_IN);
        customReg.freeze();
        var customLookup = HolderLookup.Provider.create(customReg);

        write("a", INDEX, "{\"entries\":[\"a:cond\"]}");
        write("a", "a/loot_modifiers/cond", """
                {
                  "fish:conditions": [
                    { "type": "fish:registered", "registry": "test:custom_things", "value": "test:widget" }
                  ],
                  "type": "neoforge:add_table",
                  "table": "test:extra"
                }
                """);
        var ops = new ConditionalOps<JsonElement>(JsonOps.INSTANCE, customLookup,
                new ReloadConditions(customLookup, id -> false));
        packs.load(Map.of("a", List.of(root.resolve("a"))), ops, null);
        var snapshot = packs.snapshot();
        assertEquals(1, snapshot.loot().size());
        assertEquals("a:cond", snapshot.loot().getFirst().id().toString());
    }
}
