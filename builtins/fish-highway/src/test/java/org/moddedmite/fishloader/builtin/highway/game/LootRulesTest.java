package org.moddedmite.fishloader.builtin.highway.game;

import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.*;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;
import org.moddedmite.fishloader.builtin.highway.api.LootTables;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LootRulesTest {
    @TempDir Path root;
    private final Identifier parent = Identifier.parse("test:parent");
    private final Identifier child = Identifier.parse("test:child");
    private final Identifier ore = Identifier.parse("test:ore");
    private final Identifier dust = Identifier.parse("test:dust");
    private final LootTables tables = new LootTables(Map.of(
            parent, table(Entry.table(child, 1)), child, table(Entry.item(ore, 1, 2))));

    private static LootDefinition table(Entry entry) {
        return new LootDefinition(List.of(new Pool(1, List.of(entry), List.of())));
    }

    private LootRules rules(String... json) throws IOException {
        var dir = Files.createDirectories(root.resolve("test/loot_modifiers"));
        for (int i = 0; i < json.length; i++) Files.writeString(dir.resolve(i + ".json"), json[i]);
        var provider = HolderLookup.Provider.create();
        var packs = new ModifierPacks();
        packs.load(Map.of("test", List.of(root)), new ConditionalOps<>(JsonOps.INSTANCE, provider,
                new ConditionContext(provider, id -> true)), null);
        return new LootRules(tables, packs.snapshot(), id -> 64, id -> {}, id -> {});
    }

    @Test void rootOnlyAndOrderedEdits() throws IOException {
        var rules = rules("""
                {"type":"neoforge:add_table","table":"test:child","target_table":"test:parent"}
                """, """
                {"type":"fish:replace_item","item":"test:ore","replacement":"test:dust"}
                """, """
                {"type":"fish:add_item","item":"test:ore"}
                """);
        assertEquals(List.of(new Drop(dust,2), new Drop(dust,2), new Drop(ore,1)),
                rules.roll(parent, null, new ChestContext(), new Random(1)));
    }

    @Test void emptyAndNativeSelectors() throws IOException {
        var rules = rules("""
                {"type":"fish:remove_item","item":"test:ore","target_table":"test:parent"}
                """, """
                {"type":"fish:add_item","item":"test:dust","entity":"test:pig",
                 "conditions":[{"condition":"minecraft:killed_by_player"}]}
                """);
        var random = new Random(1);
        assertTrue(rules.roll(parent, null, new ChestContext(), random).isEmpty());
        var pig = Identifier.parse("test:pig");
        var original = new Drop(ore, 2);
        var drops = rules.modify(List.of(original), null, pig, new EntityContext(null,true), random);
        assertSame(original, drops.getFirst());
        assertEquals(new Drop(dust,1), drops.getLast());
        assertTrue(rules.modify(List.of(), null, pig, new EntityContext(null,false), random).isEmpty());
    }

    @Test void skippedRuleDoesNotConsumeRandom() throws IOException {
        var rules = rules("""
                {"type":"fish:add_item","target_table":"test:child","item":"test:dust",
                 "condition":{"condition":"minecraft:random_chance","chance":0.5}}
                """);
        var a = new Random(5);
        var b = new Random(5);
        assertEquals(tables.roll(parent, new ChestContext(), a), rules.roll(parent,null,new ChestContext(),b));
        assertEquals(a.nextLong(), b.nextLong());
    }

    @Test void invalidReferencesAndTyposFail() {
        assertThrows(IllegalArgumentException.class, () -> rules("""
                {"type":"neoforge:add_table","table":"test:missing"}
                """));
        assertThrows(IOException.class, () -> rules("""
                {"type":"fish:add_item","item":"test:ore","target_tabel":"test:parent"}
                """));
    }
}
