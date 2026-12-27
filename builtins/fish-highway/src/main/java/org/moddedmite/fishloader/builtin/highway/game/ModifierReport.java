package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.Packet;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.world.*;
import org.moddedmite.fishloader.builtin.highway.api.ModifierDiagnostics;

/** Static declarations and actual activation decisions. Never execute mod callbacks to explain a query. */
final class ModifierReport {
    private record Key(String directory, Identifier id) {}
    record Row(String kind, String id, String type, String origin, String status, String phase,
               int order, Map<String,List<String>> selectors) {
        boolean mentions(Identifier target) {
            for (var field : selectors.entrySet()) for (String name : field.getValue()) {
                if (name.startsWith("#")) {
                    var tag = Identifier.tryParse(name.substring(1));
                    if (tag == null) continue;
                    if (field.getKey().equals("biomes") && BiomeRules.matchesTag(tag,target)
                            || field.getKey().equals("structures") && StructureRules.matchesTag(tag,target)) return true;
                } else if (target.equals(Identifier.tryParse(name))) return true;
            }
            return false;
        }
        String summary() {
            return kind + " " + id + " " + status + " " + type + " " + phase + (order < 0 ? "" : " order=" + order);
        }
    }

    static void install(ModifierPacks.Snapshot snapshot) {
        var report = new ModifierReport(snapshot);
        ModifierDiagnostics.of(Packet.class).bind(report::query);
    }

    private final List<Row> rows;
    ModifierReport(ModifierPacks.Snapshot snapshot) {
        var latest = new HashMap<Key,ModifierPacks.Source>();
        for (var source : snapshot.sources()) latest.put(new Key(source.directory(),source.id()),source);
        var active = new HashMap<String,ModifierPacks.Entry<?>>();
        var order = new HashMap<String,Integer>();
        for (var entries : List.of(snapshot.loot(),snapshot.biomes(),snapshot.structures())) {
            int index = 0;
            for (var e : entries) {
                active.put(e.origin(),e);
                order.put(e.origin(),index++);
            }
        }
        var result = new ArrayList<Row>();
        for (var source : snapshot.sources()) {
            var kind = switch (source.directory()) {
                case "loot_modifiers" -> "loot";
                case "neoforge/biome_modifier" -> "biome";
                default -> "structure";
            };
            var entry = active.get(source.origin());
            boolean legacy = kind.equals("loot") && source.id().toString().equals("neoforge:global_loot_modifiers");
            String status = source.filtered() ? "condition_false" : legacy ? "legacy_index"
                    : latest.get(new Key(source.directory(),source.id())) != source ? "overridden"
                    : entry != null ? "active" : source.type().equals("neoforge:none") ? "disabled" : "unlisted";
            String phase = entry == null ? "" : switch (entry.value()) {
                case IGlobalLootModifier loot -> "priority=" + loot.priority();
                case BiomeModifiers.Rule rule -> rule.when().name();
                case StructureModifiers.AddSpawnsStructureModifier add -> "ADD";
                case StructureModifiers.RemoveSpawnsStructureModifier remove -> "REMOVE";
                case StructureModifiers.ClearSpawnsStructureModifier clear -> "REMOVE";
                default -> "custom";
            };
            result.add(new Row(kind,source.id().toString(),source.type(),source.origin(),status,phase,
                    order.getOrDefault(source.origin(),-1),source.selectors()));
        }
        rows = List.copyOf(result);
    }

    List<String> query(String action, String target) throws IOException {
        if (action.equals("dump")) {
            var dir = Files.createDirectories(Path.of(System.getProperty("fish.modifier.reportDir","debug/modifiers")));
            var path = dir.resolve("rules.json");
            var report = new LinkedHashMap<String,Object>();
            report.put("scope","startup");
            report.put("nativeSupport",List.of("loot:bound_or_explicit_source","biome:spawns_and_added_ores",
                    "structure:swamp_hut_monster"));
            report.put("rules",rows);
            Files.writeString(path,new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(report));
            return List.of("Wrote " + path);
        }
        if (action.equals("list")) return rows.isEmpty() ? List.of("No modifier resources") : rows.stream().map(Row::summary).toList();
        boolean inspect = action.equals("inspect");
        if (!inspect && !action.equals("explain")) throw new IllegalArgumentException(action);
        var id = Identifier.parse(target);
        var lines = new ArrayList<String>();
        for (var row : rows) {
            if (inspect ? row.id.equals(id.toString()) : row.mentions(id)) {
                lines.add(row.summary());
                lines.add(row.origin + " " + row.selectors);
            }
        }
        if (lines.isEmpty()) throw new IllegalArgumentException("No declared modifier match for " + id);
        return lines;
    }
}
