package org.moddedmite.fishloader.builtin.highway.game.reload.modifier;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import com.google.gson.JsonElement;
import com.mojang.serialization.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.common.loot.NeoForgeLootModifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ModifierPacksTest {
    @TempDir Path root;
    private static final String ADD_TABLE = "{\"type\":\"neoforge:add_table\",\"table\":\"test:extra\"}";
    ModifierPacksTest() {
        NeoForgeLootModifiers.bootstrap();
    }

    private void write(String mod, String path, String json) throws IOException {
        var file = root.resolve(mod).resolve("data").resolve(path + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }

    private ModifierPacks.Snapshot load(String... mods) throws IOException {
        var roots = new LinkedHashMap<String, List<Path>>();
        for (var mod : mods) roots.put(mod, List.of(root.resolve(mod)));
        var provider = HolderLookup.Provider.create();
        var ops = new ConditionalOps<JsonElement>(JsonOps.INSTANCE, provider, new ReloadConditions(provider, roots::containsKey));
        return ModifierPacks.prepare(HighwayResourceManager.read(roots, List.of(), null), null, ops);
    }

    @Test void reportRetainsOverridesAndFilteredSources() throws IOException {
        write("a", "a/loot_modifiers/drop", ADD_TABLE);
        write("b", "a/loot_modifiers/drop", """
                {"neoforge:conditions":[{"type":"neoforge:never"}],"type":"bad:type"}
                """);
        var report = new ModifierReport(load("a", "b"));
        var lines = report.query("inspect", "a:drop");
        assertTrue(lines.stream().anyMatch(line -> line.contains("overridden")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("condition_false")));
        assertThrows(IllegalArgumentException.class, () -> report.query("inspect", "a:absent"));
    }

    @Test void overriddenJsonIsNotParsedOrEvaluated() throws IOException {
        write("a", "a/loot_modifiers/drop", "{broken");
        write("b", "a/loot_modifiers/drop", ADD_TABLE);
        var snapshot = load("a", "b");
        assertNotNull(snapshot.loot().getModifier(Identifier.parse("a:drop")));
        var lines = new ModifierReport(snapshot).query("inspect", "a:drop");
        assertEquals(4, lines.size());
        assertTrue(lines.get(0).contains("overridden"));
        assertTrue(lines.get(1).startsWith("mod/a data/a/loot_modifiers/drop.json "));
        assertTrue(lines.get(2).contains("active"));
        assertTrue(lines.get(3).startsWith("mod/b data/a/loot_modifiers/drop.json "));
        assertThrows(IOException.class, () -> load("a"));
    }

    @Test void globalLootModifiersUsePriorityAndWinningFile() throws IOException {
        write("a", "a/loot_modifiers/drop", ADD_TABLE);
        write("b", "b/loot_modifiers/drop", ADD_TABLE.replace("{", "{\"priority\":1300,"));
        var manager = load("a", "b").loot();
        var sorted = manager.getSortedModifiers().iterator();
        assertSame(manager.getModifier(Identifier.parse("b:drop")), sorted.next());
        var second = sorted.next();
        assertEquals("a:drop", manager.getId(second).toString());
        assertEquals(1000, second.priority());
        assertFalse(sorted.hasNext());
        write("b", "a/loot_modifiers/drop", "{\"neoforge:conditions\":[{\"type\":\"neoforge:never\"}]}");
        var previous = load("a", "b");
        assertNull(previous.loot().getModifier(Identifier.parse("a:drop")));
        write("b", "a/loot_modifiers/drop", "{\"type\":\"bad:type\"}");
        assertThrows(IOException.class, () -> load("a", "b"));
        assertNotNull(previous.loot().getModifier(Identifier.parse("b:drop")));
    }

    @Test void explainMatchesLootTableIdCondition() throws IOException {
        write("a", "a/loot_modifiers/direct", """
                {
                  "type": "neoforge:add_table",
                  "condition":
                    { "condition": "neoforge:loot_table_id", "loot_table_id": "example:blocks/copper_ore" },
                  "table": "example:extra"
                }
                """);
        write("a", "a/loot_modifiers/nested", """
                {
                  "type": "neoforge:add_table",
                  "condition":
                    {
                      "condition": "minecraft:any_of",
                      "terms": [
                        { "condition": "neoforge:loot_table_id", "loot_table_id": "example:blocks/copper_ore" }
                      ]
                    },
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

        write("a", "a/loot_modifiers/cond", """
                {
                  "neoforge:conditions": [
                    { "type": "neoforge:registered", "registry": "test:custom_things", "value": "test:widget" }
                  ],
                  "type": "neoforge:add_table",
                  "table": "test:extra"
                }
                """);
        var ops = new ConditionalOps<JsonElement>(JsonOps.INSTANCE, customLookup,
                new ReloadConditions(customLookup, id -> false));
        var resources = HighwayResourceManager.read(Map.of("a", List.of(root.resolve("a"))), List.of(), null);
        var snapshot = ModifierPacks.prepare(resources, null, ops);
        assertNotNull(snapshot.loot().getModifier(Identifier.parse("a:cond")));
    }
}
