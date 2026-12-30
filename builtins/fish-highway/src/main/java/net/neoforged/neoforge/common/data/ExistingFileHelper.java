package net.neoforged.neoforge.common.data;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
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
    private HolderLookup.Provider lookup = HolderLookup.Provider.EMPTY;
    private Predicate<String> modLoaded = id -> org.moddedmite.fishloader.api.Loader.getInstance().hasMod(id);
    private Function<PackType, ResourceManager> resources;

    private boolean client = true;
    private List<String> diagnostics = List.of();

    public ExistingFileHelper(List<Path> roots) { this.roots = List.copyOf(roots); }

    public void useResourceManager(Function<PackType, ResourceManager> resources) {
        this.resources = Objects.requireNonNull(resources);
    }

    public void useRegistration(HolderLookup.Provider lookup, Predicate<String> modLoaded) {
        this.lookup = Objects.requireNonNull(lookup);
        this.modLoaded = Objects.requireNonNull(modLoaded);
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
                guards(condition, path.getName(1).toString(), null, null, false));
        Path prefix = subpackPrefix == null ? null : checked(subpackPrefix);
        references.add(new Reference(source, checked(path), null, optional, prefix));
    }

    public void registry(String source, String registry, Identifier id, boolean tag, boolean optional) {
        registry(source, registry, id, tag, optional, List.of());
    }

    public void registry(String source, String registry, Identifier id, boolean tag, boolean optional,
                         List<ICondition> conditions) {
        optional |= conditions.stream().anyMatch(condition ->
                guards(condition, id.getNamespace(), registry, id, tag));
        var table = ResourceKey.<Object>createRegistryKey(Identifier.parse(registry));
        if (!tag) {
            if (lookup.lookup(table).flatMap(values -> values.get(ResourceKey.create(table, id))).isPresent()) return;
        }
        Path file = tag ? checked(Path.of("data", id.getNamespace(), Registries.tagsDirPath(table), id.getPath()+".json")) : null;
        references.add(new Reference(source, file, (tag ? "#" : "") + registry + " " + id, optional, null));
    }

    // An OR only guarantees a dependency if every successful branch requires it.
    private boolean guards(ICondition condition, String namespace, String registry, Identifier id, boolean tag) {
        if (condition instanceof AndCondition and) return and.children().stream()
                .anyMatch(child -> guards(child, namespace, registry, id, tag));
        if (condition instanceof OrCondition or) return !or.values().isEmpty() && or.values().stream()
                .allMatch(child -> guards(child, namespace, registry, id, tag));
        if (condition instanceof ModLoadedCondition mod && mod.modid().equals(namespace)) {
            return !modLoaded.test(namespace);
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
            String detail = ref.source + " -> " + (ref.key == null ? ref.file : ref.key);
            if (ref.optional) notes.add("Optional missing " + detail);
            else errors.add("Missing resource " + detail);
        }
        diagnostics = List.copyOf(notes);
        if (!errors.isEmpty()) throw new IllegalStateException(String.join("\n",errors) + "\nRoots: " + roots);
    }

    public void resetReferences() { references.clear(); diagnostics = List.of(); }
}
