package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.RegistryOps;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.moddedmite.fishloader.builtin.highway.api.DataMapLayers;

final class DataMapReport {
    private record Row(String map, String mod, String origin, DataMapLayers.Change change) {}
    private final List<Row> history = new ArrayList<>();
    private final Map<String, DataMapType<?,?>> types = new TreeMap<>();
    private final HolderLookup.Provider lookup;
    private final MappedRegistry.DataMaps.Batch values;

    DataMapReport(HolderLookup.Provider lookup, List<DataMapType<?,?>> types, MappedRegistry.DataMaps.Batch values) {
        this.lookup = lookup;
        this.values = values;
        for (var type : types) this.types.put(DataMapSync.name(type), type);
    }

    void record(String map, String mod, String origin, DataMapLayers.Change change) {
        history.add(new Row(map, mod, origin, change));
    }

    private <R,T> Map<String,JsonElement> encode(DataMapType<R,T> type) {
        var result = new TreeMap<String,JsonElement>();
        var ops = RegistryOps.forLookup(lookup);
        values.get(type).forEach((key,value) -> result.put(key.identifier().toString(),
                type.codec().encodeStart(ops,value).getOrThrow()));
        return result;
    }

    List<String> query(String action, String arguments) throws IOException {
        if (action.equals("list")) return List.copyOf(types.keySet());
        if (action.equals("dump")) {
            var directory = Files.createDirectories(Path.of(System.getProperty("fish.dataMaps.reportDir", "debug/data_maps")));
            var gson = new GsonBuilder().setPrettyPrinting().create();
            var data = new TreeMap<String,Object>();
            types.forEach((key,type) -> data.put(key, encode(type)));
            Files.writeString(directory.resolve("values.json"), gson.toJson(data));
            Files.writeString(directory.resolve("history.json"), gson.toJson(history));
            Files.writeString(directory.resolve("index.json"), gson.toJson(types.keySet()));
            return List.of(directory.toString());
        }
        var args = arguments.trim().split("\\s+");
        if (args.length != 2) throw new IllegalArgumentException("Expected [registry/]map target");
        var matches = types.entrySet().stream().filter(e -> e.getKey().equals(args[0])
                || e.getValue().id().toString().equals(args[0])).toList();
        if (matches.size() != 1) throw new IllegalArgumentException("Unknown or ambiguous map. Use /fish datamaps list");
        var name = matches.getFirst().getKey();
        var lines = new ArrayList<String>();
        if (action.equals("trace")) {
            for (var row : history) {
                var change = row.change();
                if (row.map().equals(name) && (change.target().equals("*") || change.target().equals(args[1])))
                    lines.add(row.mod() + " " + change.operation() + " " + change.selector() + " " + row.origin());
            }
        } else if (!action.equals("get")) throw new IllegalArgumentException("Unknown data map command");
        lines.add(name + " " + args[1] + " = " + encode(matches.getFirst().getValue()).get(args[1]));
        return lines;
    }
}
