package net.minecraft.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
    private final CompletableFuture<HolderLookup.Provider> lookup = CompletableFuture.completedFuture(HolderLookup.Provider.create());

    @Test void glmGeneratesOnlyConditionalModifier() {
        net.minecraft.world.level.storage.loot.LootRegistries.bootstrap();
        net.neoforged.neoforge.common.loot.NeoForgeLootModifiers.bootstrap();
        var provider = new GlobalLootModifierProvider(new PackOutput(root).withModId("test"), lookup) {
            protected void start() {
                add("bonus", new AddTableLootModifier(Optional.empty(), 10,
                        ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:replaced"))));
                add("bonus", new AddTableLootModifier(
                        Optional.of(net.minecraft.core.Holder.direct(
                                net.minecraft.world.level.storage.loot.predicates.AllOfCondition.allOf(
                                        LootTableIdCondition.builder(Identifier.parse("minecraft:entities/zombie")),
                                        LootItemKilledByPlayerCondition.killedByPlayer()).build())), 1200,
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
        assertEquals(1, files.size());

        var json = JsonParser.parseString(files.get(root.resolve("data/test/loot_modifiers/bonus.json"))).getAsJsonObject();
        assertEquals("neoforge:add_table", json.get("type").getAsString());
        assertEquals("test:extra", json.get("table").getAsString());
        assertEquals(2, json.getAsJsonObject("condition").getAsJsonArray("terms").size());
        assertEquals("other", json.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("modid").getAsString());

        assertEquals(1200, json.get("priority").getAsInt());
    }

    @Test void biomeModifiersHaveStableCodecs() {
        if (NeoForgeRegistries.BIOME_MODIFIER_SERIALIZERS.size() == 0) BiomeModifiers.bootstrap();
        var codec = BiomeModifier.DIRECT_CODEC;
        for (var value : List.<BiomeModifier>of(
                new BiomeModifiers.RemoveFeaturesBiomeModifier(HolderSet.empty(), HolderSet.empty(),
                        Set.of(net.minecraft.world.level.levelgen.GenerationStep.Decoration.UNDERGROUND_ORES)),
                new BiomeModifiers.AddCarversBiomeModifier(HolderSet.empty(), HolderSet.empty()),
                new BiomeModifiers.RemoveSpawnsBiomeModifier(HolderSet.empty(), HolderSet.empty()),
                new BiomeModifiers.AddSpawnCostsBiomeModifier(HolderSet.empty(), HolderSet.empty(),
                        new net.minecraft.world.level.biome.MobSpawnSettings.MobSpawnCost(1, 0.75)))) {
            var encoded = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
            var decoded = codec.parse(JsonOps.INSTANCE, encoded).getOrThrow();
            assertEquals(value.getClass(), decoded.getClass());
            assertEquals(encoded, codec.encodeStart(JsonOps.INSTANCE, decoded).getOrThrow());
        }
        var invalid = JsonParser.parseString("""
                {"type":"neoforge:add_features","biomes":[],"features":[],"step":"wrong"}
                """);
        assertTrue(codec.parse(JsonOps.INSTANCE, invalid).error().isPresent());
        assertThrows(IllegalArgumentException.class, () -> new net.minecraft.util.random.Weighted<>(item, -1));
    }
}
