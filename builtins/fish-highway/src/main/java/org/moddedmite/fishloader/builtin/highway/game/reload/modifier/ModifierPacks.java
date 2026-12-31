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

    private static LootModifierManager readLoot(HighwayResourceManager roots, ConditionalOps<JsonElement> ops,
            ConditionDiagnostics report, List<Source> sources) throws IOException {
        var modifiers = new TreeMap<Identifier, IGlobalLootModifier>();
        String directory = "loot_modifiers";
        for (var stack : roots.data().stacks(directory)) {
            var winner = stack.getLast();
            for (var lower : stack.subList(0, stack.size() - 1))
                sources.add(new Source(directory, lower.id(), lower.origin(), false, "", Map.of()));
            try {
                var body = winner.filter(winner.readJson(), ops, report);
                sources.add(Source.of(directory, winner.id(), winner.origin(), body.map(JsonElement::getAsJsonObject).orElse(null)));
                if (body.isPresent()) modifiers.put(winner.id(),
                        IGlobalLootModifier.DIRECT_CODEC.parse(ops, body.get()).getOrThrow());
            } catch (RuntimeException e) {
                throw new IOException(winner.origin() + " [" + winner.id() + "] " + e.getMessage(), e);
            }
        }
        return new LootModifierManager(modifiers);
    }
}
