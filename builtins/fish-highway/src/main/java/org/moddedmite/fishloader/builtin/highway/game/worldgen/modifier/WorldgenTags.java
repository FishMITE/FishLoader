package org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier;

import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.resources.TagFileReader;

import java.io.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagFile;

final class WorldgenTags {
    static Map<Identifier, Set<Identifier>> load(HighwayResourceManager resources, String kind, Map<Identifier,List<TagFile.TagEntry>> files) throws IOException {
        var tags = new HashMap<Identifier, Set<Identifier>>();
        resources.layers("tags/worldgen/" + kind, (id, source, json) -> {
            try {
                var tag = TagFileReader.read(json);
                var values = files.computeIfAbsent(id, ignored -> new ArrayList<>());
                if (tag.replace()) values.clear();
                values.addAll(tag.values());
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }, DataFiles.conditions(true), null, (id, source) -> {});
        for (var key : files.keySet()) resolve(key, files, new LinkedHashSet<>(), tags);
        return Map.copyOf(tags);
    }

    private static Set<Identifier> resolve(Identifier tag, Map<Identifier,List<TagFile.TagEntry>> files, Set<Identifier> path, Map<Identifier, Set<Identifier>> tags) {
        if (tags.containsKey(tag)) return tags.get(tag);
        if (!path.add(tag)) throw new IllegalArgumentException("Worldgen tag cycle " + path + " -> " + tag);
        var result = new HashSet<Identifier>();
        for (var entry : files.get(tag)) {
            if (!entry.nested()) result.add(entry.id());
            else if (files.containsKey(entry.id())) result.addAll(resolve(entry.id(), files, path, tags));
            else if (entry.required()) throw new IllegalArgumentException("Missing worldgen tag " + entry.id());
        }
        path.remove(tag);
        tags.put(tag, Set.copyOf(result));
        return result;
    }

}
