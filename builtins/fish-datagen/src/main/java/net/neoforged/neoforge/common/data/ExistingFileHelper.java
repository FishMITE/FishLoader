package net.neoforged.neoforge.common.data;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;

/** Validate against the pending batch and explicit dependency roots, never stale output. */
public final class ExistingFileHelper {
    private record Reference(String source, Path file, String key, boolean optional) {}
    private final List<Path> roots;
    private final Set<Path> required = ConcurrentHashMap.newKeySet();
    private final Set<Reference> references = ConcurrentHashMap.newKeySet();
    private Set<String> dependencies;
    private boolean client = true;
    private List<String> diagnostics = List.of();

    public ExistingFileHelper(List<Path> roots) { this.roots = List.copyOf(roots); }

    /** A supplied inventory is complete, including vanilla and the generating mod. */
    public void dependencyList(Path path) throws IOException {
        var keys = new HashSet<String>();
        for (String line : Files.readAllLines(path)) {
            line = line.strip();
            if (line.isEmpty() || line.startsWith("//")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length != 2 || !parts[0].matches("#?[a-z0-9_./-]+"))
                throw new IOException("Invalid dependency in " + path + ": " + line);
            keys.add(parts[0] + " " + Identifier.parse(parts[1]));
        }
        dependencies = Set.copyOf(keys);
    }

    public void includeClient(boolean enabled) { client = enabled; }
    public List<String> diagnostics() { return diagnostics; }

    private static Path checked(Path relative) {
        if (relative.isAbsolute() || !relative.normalize().equals(relative) || relative.startsWith("..")
                || relative.toString().isEmpty()) throw new IllegalArgumentException("Invalid reference " + relative);
        return relative;
    }

    public void require(Path relative) { required.add(checked(relative)); }

    public void file(String source, Path path) {
        if (client || !path.startsWith("assets")) references.add(new Reference(source, checked(path), null, false));
    }

    public void registry(String source, String registry, Identifier id, boolean tag, boolean optional) {
        Path file = tag ? checked(Path.of("data", id.getNamespace(), "tags", registry, id.getPath()+".json")) : null;
        references.add(new Reference(source, file, (tag ? "#" : "") + registry + " " + id, optional));
    }

    private boolean exists(Path path, PackOutput output, Set<Path> generated) {
        return generated.contains(output.root().resolve(path))
                || roots.stream().anyMatch(root -> Files.isRegularFile(root.resolve(path)));
    }

    public void validate(PackOutput output, Set<Path> generated) {
        var errors = new TreeSet<String>();
        var notes = new TreeSet<String>();
        for (Path path : required) {
            if (!exists(path, output, generated)) errors.add("Missing resource " + path);
        }
        for (var ref : references) {
            if (ref.file != null && exists(ref.file, output, generated)) continue;
            if (ref.key != null && dependencies != null && dependencies.contains(ref.key)) continue;
            String detail = ref.source + " -> " + (ref.key == null ? ref.file : ref.key);
            if (ref.key != null && dependencies == null) notes.add("Unverified external " + detail);
            else if (ref.optional) notes.add("Optional missing " + detail);
            else errors.add("Missing resource " + detail);
        }
        diagnostics = List.copyOf(notes);
        if (!errors.isEmpty()) throw new IllegalStateException(String.join("\n",errors) + "\nRoots: " + roots);
    }

    public void resetReferences() { references.clear(); diagnostics = List.of(); }
}
