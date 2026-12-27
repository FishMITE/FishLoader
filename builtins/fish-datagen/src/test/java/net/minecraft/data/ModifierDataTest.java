package net.minecraft.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import net.neoforged.neoforge.common.data.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;
import static org.junit.jupiter.api.Assertions.*;

class ModifierDataTest {
    @TempDir Path root;
    private final Identifier item = Identifier.parse("test:tin");
    private final Identifier rule = Identifier.parse("test:bonus");
    private final CompletableFuture<HolderLookup.Provider> lookup = CompletableFuture.completedFuture(HolderLookup.Provider.create());

    @Test void guardedLootIsRepeatableAndIndependent() {
        var provider = new GlobalLootModifierProvider(new PackOutput(root),lookup) {
            protected void start() {
                add(rule,ModifierData.addItem(item,2).priority(25).condition(LootDefinition.Condition.playerKill()),
                        NeoForgeConditions.modLoaded("other"));
            }
        };
        var files = new LinkedHashMap<Path,String>();
        CachedOutput sink = (path, bytes) -> files.put(path,new String(bytes,StandardCharsets.UTF_8));
        provider.run(sink).join();
        var original = Map.copyOf(files);
        files.clear();
        provider.run(sink).join();
        assertEquals(original, files);
        assertEquals(1, files.size());
        var json = JsonParser.parseString(files.get(root.resolve("data/test/loot_modifiers/bonus.json"))).getAsJsonObject();
        assertEquals("minecraft:killed_by_player", json.getAsJsonObject("condition").get("condition").getAsString());
        assertEquals(25,json.get("priority").getAsInt());
        assertEquals("other",json.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("modid").getAsString());
    }

    @Test void duplicateRuleFailsBeforeWriting() {
        var provider = new GlobalLootModifierProvider(new PackOutput(root),lookup) {
            protected void start() {
                add(rule,ModifierData.addItem(item,1));
                add(rule,ModifierData.removeItem(item));
            }
        };
        var failure = assertThrows(CompletionException.class, () -> provider.run((path,bytes) -> fail()).join());
        assertInstanceOf(IllegalArgumentException.class, failure.getCause());
    }

    @Test void builtinsHaveStableCodecsAndRejectBadRanges() {
        for (var value : List.of(ModifierData.features("#test:hot",item,"underground_ores",false),
                ModifierData.carvers("test:hot",item,true), ModifierData.clearSpawns("test:tower","monster"),
                ModifierData.removeSpawn(ModifierData.BIOME,"test:plain",item),
                ModifierData.addSpawn(ModifierData.STRUCTURE,"test:tower",item,10,1,2),
                ModifierData.replaceItem(rule,item),ModifierData.addTable(item).targetTable(rule))) {
            var encoded = ModifierData.CODEC.encodeStart(JsonOps.INSTANCE,value).getOrThrow();
            assertEquals(value.json(),ModifierData.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().json());
        }
        assertThrows(IllegalArgumentException.class, () -> ModifierData.addSpawn(ModifierData.BIOME,"test:plain",item,2,4,2));
        assertThrows(IllegalArgumentException.class, () -> ModifierData.features("test:plain",item,"wrong",true));
        assertThrows(IllegalArgumentException.class, () -> ModifierData.addItem(item,0));
    }
}
