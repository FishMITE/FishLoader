package org.moddedmite.fishloader.builtin.highway.game.reload.modifier;

import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;

public final class ModifierPacks {
    private ModifierPacks() {}

    record Source(String directory, Identifier id, String origin, boolean filtered, String type,
                  Map<String,List<String>> selectors) {
        static Source of(String directory, Identifier id, String origin, JsonObject json) {
            if (json == null) return new Source(directory,id,origin,true,"",Map.of());
            var selectors = new TreeMap<String,List<String>>();
            for (var key : List.of("biomes","structures","table","features","carvers",
                    "entity_types","step","steps","categories","bounding_box","spawners")) {
                var value = json.get(key);
                if (value == null) continue;
                var fields = new ArrayList<String>();
                for (var element : value.isJsonArray() ? value.getAsJsonArray().asList() : List.of(value)) {
                    if (element.isJsonObject() && key.equals("spawners")) element = element.getAsJsonObject().get("type");
                    if (element != null && element.isJsonPrimitive()) fields.add(element.getAsString());
                }
                selectors.put(key,List.copyOf(fields));
            }
            if (json.has("condition")) {
                var tableIds = new ArrayList<String>();
                collectLootTableIds(json.get("condition"), tableIds);
                if (!tableIds.isEmpty()) selectors.put("loot_table_id", List.copyOf(tableIds));
            }
            var type = json.get("type");
            return new Source(directory,id,origin,false,type != null && type.isJsonPrimitive() ? type.getAsString() : "",
                    Collections.unmodifiableMap(selectors));
        }

        private static void collectLootTableIds(JsonElement element, List<String> out) {
            if (element == null) return;
            if (element.isJsonArray()) {
                for (var child : element.getAsJsonArray()) collectLootTableIds(child, out);
                return;
            }
            if (!element.isJsonObject()) return;
            var obj = element.getAsJsonObject();
            var target = obj.get("loot_table_id");
            if (target != null && target.isJsonPrimitive() && target.getAsJsonPrimitive().isString()) {
                out.add(target.getAsString());
            }
            if (obj.has("terms")) collectLootTableIds(obj.get("terms"), out);
            if (obj.has("term")) collectLootTableIds(obj.get("term"), out);
        }
    }
    public record Snapshot(LootModifierManager loot, List<Source> sources) {}

    public static Snapshot prepare(HighwayResourceManager resources, ConditionDiagnostics report,
                                   ConditionalOps<JsonElement> context) throws IOException {
        var sources = new ArrayList<Source>();
        var drops = readLoot(resources, context, report, sources);
        return new Snapshot(drops, List.copyOf(sources));
    }

    private record File(String origin, JsonObject body) {}

    private static LootModifierManager readLoot(HighwayResourceManager roots, ConditionalOps<JsonElement> ops,
            ConditionDiagnostics report, List<Source> sources) throws IOException {
        var files = collect("loot_modifiers", roots, ops, report, sources);
        var modifiers = new LinkedHashMap<Identifier, IGlobalLootModifier>();
        for (var entry : files.entrySet()) {
            var file = entry.getValue();
            if (file.body == null) continue;
            try {
                modifiers.put(entry.getKey(), IGlobalLootModifier.DIRECT_CODEC.parse(ops, file.body).getOrThrow());
            } catch (RuntimeException e) {
                throw new IOException(file.origin + " [" + entry.getKey() + "] " + e.getMessage(), e);
            }
        }
        return new LootModifierManager(modifiers);
    }

    private static Map<Identifier, File> collect(String directory, HighwayResourceManager roots,
            ConditionalOps<JsonElement> ops, ConditionDiagnostics report, List<Source> sources) throws IOException {
        var files = new TreeMap<Identifier, File>();
        roots.layers(directory, (id, origin, body) -> {
            sources.add(Source.of(directory, id, origin, body));
            files.put(id, new File(origin, body));
        }, ops, report, (id, origin) -> {
            sources.add(Source.of(directory, id, origin, null));
            files.put(id, new File(origin, null));
        });
        return files;
    }
}
