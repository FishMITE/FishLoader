package net.neoforged.neoforge.common.data;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.*;

/** Validate against the pending batch and explicit dependency roots, never stale output. */
public final class ExistingFileHelper {
    private record Reference(String source, Path file, String key, boolean optional, Path prefix) {}
    private final List<Path> roots;
    private final Set<Path> required = ConcurrentHashMap.newKeySet();
    private final Set<Reference> references = ConcurrentHashMap.newKeySet();
    private Set<String> dependencies;
    private HolderLookup.Provider lookup;
    private Function<PackType, ResourceManager> resources;

    public void useRegistration(HolderLookup.Provider lookup, Function<PackType, ResourceManager> resources) {
        this.lookup = lookup;
        this.resources = resources;
    }

    private Set<String> knownNamespaces = Set.of();
    private boolean client = true;
    private List<String> diagnostics = List.of();

    public ExistingFileHelper(List<Path> roots) { this.roots = List.copyOf(roots); }

    /** A supplied inventory is complete, including vanilla and the generating mod. */
    public void dependencyList(Path path) throws IOException {
        var keys = new HashSet<String>();
        var namespaces = new HashSet<String>();
        for (String line : Files.readAllLines(path)) {
            line = line.strip();
            if (line.isEmpty() || line.startsWith("//")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length != 2 || !parts[0].matches("#?[a-z0-9_./-]+"))
                throw new IOException("Invalid dependency in " + path + ": " + line);
            var id = Identifier.parse(parts[1]);
            keys.add(parts[0] + " " + id);
            namespaces.add(id.getNamespace());
        }
        dependencies = Set.copyOf(keys);
        knownNamespaces = Set.copyOf(namespaces);
    }

    /** Reserve the inventory keys without loading game objects in the standalone generator. */
    public net.minecraft.core.HolderLookup.Provider registrationLookup() {
        var registries = new TreeMap<String, net.minecraft.core.MappedRegistry<Object>>();
        for (String name : List.of("item", "block")) {
            var key = net.minecraft.resources.ResourceKey.<Object>createRegistryKey(Identifier.parse(name));
            var registry = new net.minecraft.core.MappedRegistry<>(key);
            var lookup = registry.createRegistrationLookup();
            if (dependencies != null) {
                for (String entry : dependencies) {
                    if (entry.startsWith(name + " ")) {
                        var id = Identifier.parse(entry.substring(name.length() + 1));
                        lookup.getOrThrow(net.minecraft.resources.ResourceKey.create(key, id));
                    }
                }
            }
            registries.put(name, registry);
        }
        return net.minecraft.core.HolderLookup.Provider.create(registries.values().toArray(net.minecraft.core.Registry<?>[]::new));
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
        file(source, path, List.of());
    }

    public void file(String source, Path path, List<ICondition> conditions) {
        file(source, path, conditions, null);
    }

    public void file(String source, Path path, List<ICondition> conditions, Path subpackPrefix) {
        if (!client && path.startsWith("assets")) return;
        boolean optional = path.getNameCount() > 2 && conditions.stream().anyMatch(condition ->
                guards(condition, source, path.getName(1).toString(), null, null, false));
        Path prefix = subpackPrefix == null ? null : checked(subpackPrefix);
        references.add(new Reference(source, checked(path), null, optional, prefix));
    }

    public void registry(String source, String registry, Identifier id, boolean tag, boolean optional) {
        registry(source, registry, id, tag, optional, List.of());
    }

    public void registry(String source, String registry, Identifier id, boolean tag, boolean optional,
                         List<ICondition> conditions) {
        optional |= conditions.stream().anyMatch(condition ->
                guards(condition, source, id.getNamespace(), registry, id, tag));
        var table = ResourceKey.<Object>createRegistryKey(Identifier.parse(registry));
        if (lookup != null && !tag) {
            if (lookup.lookup(table).flatMap(values -> values.get(ResourceKey.create(table, id))).isPresent()) return;
        }
        Path file = tag ? checked(Path.of("data", id.getNamespace(), Registries.tagsDirPath(table), id.getPath()+".json")) : null;
        references.add(new Reference(source, file, (tag ? "#" : "") + registry + " " + id, optional, null));
    }

    // An OR only guarantees a dependency if every successful branch requires it.
    private boolean guards(ICondition condition, String source, String namespace, String registry, Identifier id, boolean tag) {
        if (condition instanceof AndCondition and) return and.children().stream()
                .anyMatch(child -> guards(child, source, namespace, registry, id, tag));
        if (condition instanceof OrCondition or) return !or.values().isEmpty() && or.values().stream()
                .allMatch(child -> guards(child, source, namespace, registry, id, tag));
        if (condition instanceof ModLoadedCondition mod && mod.modid().equals(namespace)) {
            if (lookup != null) return !org.moddedmite.fishloader.api.Loader.getInstance().hasMod(mod.modid());
            // A supplied inventory for a present dependency still catches misspelled IDs.
            return !source.startsWith(namespace + "/") && !namespace.equals("minecraft") && !namespace.equals("mite")
                    && !knownNamespaces.contains(namespace);
        }
        if (id == null) return false;
        if (!tag && condition instanceof RegisteredCondition<?> entry)
            return entry.registryKey().registry().equals(Identifier.parse(registry)) && entry.registryKey().identifier().equals(id);
        if (tag && condition instanceof NotCondition not && not.value() instanceof TagEmptyCondition<?> test)
            return test.tag().registry().identifier().equals(Identifier.parse(registry)) && test.tag().location().equals(id);
        return false;
    }

    private boolean exists(Path path, PackOutput output, Set<Path> generated) {
        if (generated.contains(output.getOutputFolder().toAbsolutePath().normalize().resolve(path))) return true;
        if (resources != null && path.getNameCount() >= 3 && (path.startsWith("assets") || path.startsWith("data"))) {
            var type = path.startsWith("assets") ? PackType.CLIENT_RESOURCES : PackType.SERVER_DATA;
            var id = Identifier.tryBuild(path.getName(1).toString(),
                    path.subpath(2, path.getNameCount()).toString().replace(path.getFileSystem().getSeparator(), "/"));
            return id != null && resources.apply(type).getResource(id).isPresent();
        }
        return roots.stream().anyMatch(root -> Files.isRegularFile(root.resolve(path)));
    }

    public void validate(PackOutput output, Set<Path> generated) {
        var errors = new TreeSet<String>();
        var notes = new TreeSet<String>();
        for (Path path : required) {
            if (!exists(path, output, generated)) errors.add("Missing resource " + path);
        }
        for (var ref : references) {
            if (ref.file != null && (exists(ref.file, output, generated)
                    || ref.prefix != null && exists(ref.prefix.resolve(ref.file), output, generated))) continue;
            if (ref.key != null && dependencies != null && dependencies.contains(ref.key)) continue;
            String detail = ref.source + " -> " + (ref.key == null ? ref.file : ref.key);
            if (ref.key != null && dependencies == null && lookup == null) notes.add("Unverified external " + detail);
            else if (ref.optional) notes.add("Optional missing " + detail);
            else errors.add("Missing resource " + detail);
        }
        diagnostics = List.copyOf(notes);
        if (!errors.isEmpty()) throw new IllegalStateException(String.join("\n",errors) + "\nRoots: " + roots);
    }

    public void resetReferences() { references.clear(); diagnostics = List.of(); }
}
