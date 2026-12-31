package org.moddedmite.fishloader.builtin.highway.game.reload.modifier;

import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.Packet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.world.*;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ModifierDiagnostics;

/** Static declarations and actual activation decisions. Never execute mod callbacks to explain a query. */
public final class ModifierReport {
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

    public static void install() {
        ModifierDiagnostics.of(Packet.class).bind((action, target) -> HighwayResourceReload.game().report().query(action, target));
    }

    private final List<Row> rows;
    private final List<BiomeRules.Pending> pending;
    ModifierReport(ModifierPacks.Snapshot snapshot) {
        this(snapshot, List.of(), snapshot.sources(), new HashMap<>());
    }

    public static ModifierReport create(ModifierPacks.Snapshot snapshot, List<BiomeRules.Pending> pending,
                                        HighwayResourceManager resources, net.minecraft.core.HolderLookup.Provider lookup) throws IOException {
        var sources = new ArrayList<>(snapshot.sources());
        var active = new HashMap<String, Active>();
        collect(resources, sources, lookup.registryOrThrow(NeoForgeRegistries.Keys.BIOME_MODIFIERS), active);
        collect(resources, sources, lookup.registryOrThrow(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS), active);
        return new ModifierReport(snapshot, pending, sources, active);
    }

    private record Active(Object value, int order) {}

    private static void collect(HighwayResourceManager resources, List<ModifierPacks.Source> sources,
                                Registry<?> registry, Map<String, Active> active) throws IOException {
        var path = Registries.elementsDirPath(registry.key());
        var origins = new HashMap<Identifier, String>();
        for (var stack : resources.data().stacks(path)) {
            for (var file : stack) {
                var id = file.id();
                origins.put(id, file.origin());
                var body = switch (file.decision()) {
                    case "active" -> file.readJson().getAsJsonObject();
                    case "condition_false" -> null;
                    default -> new com.google.gson.JsonObject();
                };
                sources.add(ModifierPacks.Source.of(path, id, file.origin(), body));
            }
        }
        int order = 0;
        for (var holder : registry.listElements().toList()) {
            active.put(origins.get(holder.key().identifier()), new Active(holder.value(), order++));
        }
    }

    private ModifierReport(ModifierPacks.Snapshot snapshot, List<BiomeRules.Pending> pending,
                           List<ModifierPacks.Source> sources, Map<String, Active> active) {
        this.pending = pending;
        var latest = new HashMap<Key,ModifierPacks.Source>();
        for (var source : sources) latest.put(new Key(source.directory(),source.id()),source);
        int lootIndex = 0;
        for (var modifier : snapshot.loot().getSortedModifiers()) {
            var id = snapshot.loot().getId(modifier);
            var source = latest.get(new Key("loot_modifiers", id));
            active.put(source.origin(), new Active(modifier, lootIndex++));
        }
        var result = new ArrayList<Row>();
        for (var source : sources) {
            var kind = switch (source.directory()) {
                case "loot_modifiers" -> "loot";
                case "neoforge/biome_modifier" -> "biome";
                default -> "structure";
            };
            var entry = active.get(source.origin());
            String status = source.filtered() ? "condition_false"
                    : latest.get(new Key(source.directory(),source.id())) != source ? "overridden"
                    : entry != null ? "active" : "unlisted";
            String phase = entry == null ? "" : switch (entry.value()) {
                case IGlobalLootModifier loot -> "glm";
                case BiomeModifiers.AddFeaturesBiomeModifier rule -> "ADD";
                case BiomeModifiers.AddSpawnsBiomeModifier rule -> "ADD";
                case BiomeModifiers.AddCarversBiomeModifier rule -> "ADD";
                case BiomeModifiers.AddSpawnCostsBiomeModifier rule -> "ADD";
                case BiomeModifiers.RemoveFeaturesBiomeModifier rule -> "REMOVE";
                case BiomeModifiers.RemoveSpawnsBiomeModifier rule -> "REMOVE";
                case BiomeModifiers.RemoveCarversBiomeModifier rule -> "REMOVE";
                case BiomeModifiers.RemoveSpawnCostsBiomeModifier rule -> "REMOVE";
                case StructureModifiers.AddSpawnsStructureModifier add -> "ADD";
                case StructureModifiers.RemoveSpawnsStructureModifier remove -> "REMOVE";
                case StructureModifiers.ClearSpawnsStructureModifier clear -> "REMOVE";
                default -> "custom";
            };
            result.add(new Row(kind,source.id().toString(),source.type(),source.origin(),status,phase,
                    entry == null ? -1 : entry.order(),source.selectors()));
        }
        rows = List.copyOf(result);
    }

    public int pendingCount() { return pending.size(); }

    List<String> query(String action, String target) throws IOException {
        if (action.equals("dump")) {
            var dir = Files.createDirectories(Path.of("debug/modifiers"));
            var path = dir.resolve("rules.json");
            var report = new LinkedHashMap<String,Object>();
            report.put("scope","server_data");
            report.put("nativeSupport",List.of("loot:bound_or_explicit_source","biome:spawns_and_added_ores",
                    "structure:swamp_hut_monster"));
            report.put("rules",rows);
            report.put("requiresWorldRestart",pending);
            Files.writeString(path,new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(report));
            return List.of("Wrote " + path);
        }
        if (action.equals("list")) {
            var lines = new ArrayList<String>();
            rows.forEach(row -> lines.add(row.summary()));
            pending.forEach(change -> lines.add(change.summary()));
            return lines.isEmpty() ? List.of("No modifier resources") : lines;
        }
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
        for (var change : pending) if (change.mentions(id)) lines.add(change.summary());
        if (lines.isEmpty()) throw new IllegalArgumentException("No declared modifier match for " + id);
        return lines;
    }
}
