package net.minecraft.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemKilledByPlayerCondition;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import net.neoforged.neoforge.common.data.*;
import net.neoforged.neoforge.common.loot.AddTableLootModifier;
import net.neoforged.neoforge.common.loot.LootTableIdCondition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ModifierDataTest {
    @TempDir Path root;
    private final Identifier item = Identifier.parse("test:tin");
    private final Identifier rule = Identifier.parse("test:bonus");
    private final CompletableFuture<HolderLookup.Provider> lookup = CompletableFuture.completedFuture(HolderLookup.Provider.create());

    @Test void glmGeneratesModifierAndNeoForgeManifest() {
        var provider = new GlobalLootModifierProvider(new PackOutput(root), lookup, "test") {
            protected void start() {
                replace(true);
                add("bonus", new AddTableLootModifier(
                        new LootItemCondition[]{
                                LootTableIdCondition.builder(Identifier.parse("minecraft:entities/zombie")).build(),
                                LootItemKilledByPlayerCondition.killedByPlayer().build()
                        },
                        ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:extra"))),
                        NeoForgeConditions.modLoaded("other"));
            }
        };
        var files = new java.util.concurrent.ConcurrentHashMap<Path, String>();
        CachedOutput sink = (path, bytes, hash) -> files.put(path, new String(bytes, StandardCharsets.UTF_8));
        provider.run(sink).join();
        var original = Map.copyOf(files);
        files.clear();
        provider.run(sink).join();
        assertEquals(original, files);
        assertEquals(2, files.size());

        var json = JsonParser.parseString(files.get(root.resolve("data/test/loot_modifiers/bonus.json"))).getAsJsonObject();
        assertEquals("neoforge:add_table", json.get("type").getAsString());
        assertEquals("test:extra", json.get("table").getAsString());
        assertEquals(2, json.getAsJsonArray("conditions").size());
        assertEquals("other", json.getAsJsonArray("fish:conditions").get(0).getAsJsonObject().get("modid").getAsString());

        var manifest = JsonParser.parseString(
                files.get(root.resolve("data/neoforge/loot_modifiers/global_loot_modifiers.json"))).getAsJsonObject();
        assertTrue(manifest.get("replace").getAsBoolean());
        assertEquals("test:bonus", manifest.getAsJsonArray("entries").get(0).getAsString());
    }

    @Test void duplicateRuleFailsBeforeWriting() {
        var target = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:extra"));
        var provider = new GlobalLootModifierProvider(new PackOutput(root), lookup, "test") {
            protected void start() {
                add("bonus", new AddTableLootModifier(new LootItemCondition[0], target));
                add("bonus", new AddTableLootModifier(new LootItemCondition[0], target));
            }
        };
        var failure = assertThrows(CompletionException.class, () -> provider.run((path, bytes, hash) -> fail()).join());
        assertInstanceOf(IllegalArgumentException.class, failure.getCause());
    }

    @Test void biomeAndStructureModifiersHaveStableCodecs() {
        for (var value : List.of(ModifierData.features("#test:hot", item, "underground_ores", false),
                ModifierData.carvers("test:hot", item, true), ModifierData.clearSpawns("test:tower", "monster"),
                ModifierData.removeSpawn(ModifierData.BIOME, "test:plain", item),
                ModifierData.addSpawn(ModifierData.STRUCTURE, "test:tower", item, 10, 1, 2))) {
            var encoded = ModifierData.CODEC.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
            assertEquals(value.json(), ModifierData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().json());
        }
        assertThrows(IllegalArgumentException.class, () -> ModifierData.addSpawn(ModifierData.BIOME, "test:plain", item, 2, 4, 2));
        assertThrows(IllegalArgumentException.class, () -> ModifierData.features("test:plain", item, "wrong", true));
    }
}
