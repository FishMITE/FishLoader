package net.minecraft.tags;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

/** Resolves merged tag definitions without mutating the target registry. */
public final class TagLoader<T> {
    public record EntryWithSource(TagFile.TagEntry entry, String source) {}

    private final Registry<T> registry;

    public TagLoader(Registry<T> registry) {
        this.registry = registry;
    }

    public Map<TagKey<T>, List<Holder.Reference<T>>> build(Map<Identifier, List<EntryWithSource>> definitions) {
        var resolution = new Resolution(definitions);
        for (var id : definitions.keySet()) resolution.resolve(id);
        return Collections.unmodifiableMap(resolution.resolved);
    }

    private final class Resolution {
        private final Map<Identifier, List<EntryWithSource>> definitions;
        private final Map<TagKey<T>, List<Holder.Reference<T>>> resolved = new LinkedHashMap<>();

        Resolution(Map<Identifier, List<EntryWithSource>> definitions) {
            this.definitions = definitions;
        }

        // Explicit frames keep long chains of nested tags off the JVM call stack.
        private final class Frame {
            final Iterator<EntryWithSource> entries;
            final Set<Holder.Reference<T>> members = new LinkedHashSet<>();

            Frame(Identifier id) {
                entries = definitions.get(id).iterator();
            }
        }

        private void resolve(Identifier start) {
            if (resolved.containsKey(TagKey.create(registry.key(), start))) return;
            var active = new LinkedHashMap<Identifier, Frame>();
            active.put(start, new Frame(start));
            while (!active.isEmpty()) {
                var current = active.lastEntry();
                var frame = current.getValue();
                if (!frame.entries.hasNext()) {
                    var members = List.copyOf(frame.members);
                    resolved.put(TagKey.create(registry.key(), current.getKey()), members);
                    active.pollLastEntry();
                    if (!active.isEmpty()) active.lastEntry().getValue().members.addAll(members);
                    continue;
                }
                var sourced = frame.entries.next();
                var entry = sourced.entry();
                if (entry.nested() && definitions.containsKey(entry.id())) {
                    var child = resolved.get(TagKey.create(registry.key(), entry.id()));
                    if (child != null) frame.members.addAll(child);
                    else if (active.containsKey(entry.id())) {
                        throw new IllegalArgumentException("Tag cycle in " + registry.key() + " " + active.keySet()
                                + " -> #" + entry.id() + " at " + sourced.source());
                    } else active.put(entry.id(), new Frame(entry.id()));
                    continue;
                }
                if (!entry.nested()) {
                    var holder = registry.getHolder(entry.id());
                    if (holder.isPresent()) {
                        frame.members.add(holder.get());
                        continue;
                    }
                }
                if (entry.required()) throw new IllegalArgumentException("Missing " + (entry.nested() ? "#" : "")
                        + entry.id() + " in " + registry.key() + " " + active.keySet() + " at " + sourced.source());
            }
        }
    }
}
