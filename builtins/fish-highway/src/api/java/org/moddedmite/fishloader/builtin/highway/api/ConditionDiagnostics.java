package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.serialization.JavaOps;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ConditionalOps;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;

/** One startup or one pack reload. Record decisions from the actual decoder without running predicates twice. */
public final class ConditionDiagnostics {
    private final String directory;
    private final List<Map<String,Object>> applied = new ArrayList<>();
    private final List<Map<String,Object>> skipped = new ArrayList<>();
    private final List<Map<String,Object>> errors = new ArrayList<>();
    private final List<Map<String,Object>> dependencies = new ArrayList<>();

    public ConditionDiagnostics(boolean worldgen) {
        String root = System.getProperty("fish.conditions.reportDir",
                Boolean.getBoolean("fish.debug.dumpConditions") ? "debug/conditions" : null);
        directory = root == null ? null : worldgen ? root + "/worldgen" : root;
    }

    public <T> Optional<T> filter(ConditionalOps<T> ops, T input, String owner, String category,
                                  Identifier id, String source) {
        if (directory == null) return ops.filter(input);
        var raw = ops.get(input, ConditionalOps.DEFAULT_CONDITIONS_KEY).result();
        if (raw.isEmpty()) return ops.filter(input);
        var row = new TreeMap<String,Object>();
        row.put("owner", owner);
        row.put("resource", id.toString());
        row.put("category", category);
        row.put("source", source);
        try {
            var result = ops.filter(input, index -> row.put("failedIndex", index));
            var conditions = (List<?>) ops.convertTo(JavaOps.INSTANCE, raw.get());
            row.put("conditions", conditions);
            var refs = new TreeSet<String>();
            collect(conditions, refs);
            if (!refs.isEmpty()) {
                var entry = new TreeMap<>(row);
                entry.remove("conditions");
                entry.remove("failedIndex");
                entry.put("dependencies", refs);
                dependencies.add(entry);
            }
            if (result.isPresent()) {
                row.put("result", "applied");
                applied.add(row);
            } else {
                var failed = (Map<?,?>) conditions.get((int) row.get("failedIndex"));
                row.put("result", "skipped");
                row.put("condition", failed.get("type"));
                row.put("reason", switch (String.valueOf(failed.get("type"))) {
                    case "neoforge:mod_loaded" -> "MOD_NOT_LOADED";
                    case "neoforge:registered" -> "NOT_REGISTERED";
                    case "neoforge:tag_empty" -> "TAG_NOT_EMPTY";
                    default -> "CONDITION_FALSE";
                });
                skipped.add(row);
            }
            return result;
        } catch (RuntimeException error) {
            row.put("result", "error");
            row.put("reason", error.toString());
            errors.add(row);
            throw error;
        }
    }

    private static void collect(Object value, Set<String> refs) {
        if (value instanceof List<?> list) list.forEach(child -> collect(child, refs));
        if (!(value instanceof Map<?,?> map)) return;
        var registry = map.containsKey("registry") ? map.get("registry") : "minecraft:item";
        switch (String.valueOf(map.get("type"))) {
            case "neoforge:and", "neoforge:or" -> collect(map.get("values"), refs);
            case "neoforge:not" -> collect(map.get("value"), refs);
            case "neoforge:mod_loaded" -> refs.add("mod " + map.get("modid"));
            case "neoforge:registered" -> refs.add(registry + " " + map.get("value"));
            case "neoforge:tag_empty" -> refs.add("#" + registry + " " + map.get("tag"));
            default -> refs.add("condition " + map.get("type"));
        }
    }

    public void finish(Throwable failure, Function<Object,String> json) {
        if (directory == null) return;
        if (failure != null && errors.isEmpty()) errors.add(Map.of("result", "error", "reason", failure.toString()));
        try {
            var dir = Files.createDirectories(Path.of(directory));
            var index = new TreeMap<String,Object>();
            index.put("success", failure == null && errors.isEmpty());
            for (var file : Map.of("applied", applied, "skipped", skipped, "errors", errors, "dependencies", dependencies).entrySet()) {
                index.put(file.getKey(), file.getValue().size());
                Files.writeString(dir.resolve(file.getKey() + ".json"), json.apply(file.getValue()));
            }
            Files.writeString(dir.resolve("index.json"), json.apply(index));
        } catch (IOException | RuntimeException error) {
            System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Cannot write condition report", error);
        } finally {
            applied.clear();
            skipped.clear();
            errors.clear();
            dependencies.clear();
        }
    }
}
