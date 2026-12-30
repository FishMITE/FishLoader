package net.xiaoyu233.fml;

import org.moddedmite.fishloader.loader.ModRegistry;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.ModContainer;
import net.xiaoyu233.fml.util.Constants;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

public class ModResourceManager {
    /** @deprecated Mod IDs are registered automatically. Use {@link #getNamespaces()} for lookup. */
    @Deprecated(since = "4.0.0")
    public static final Set<String> namespaces = new CopyOnWriteArraySet<>(List.of("minecraft", Constants.MOD_ID));
    // These used to be public mutable fields. All resource domains now support JSON.
    @Deprecated public static final Set<String> resourceDomains = namespaces;
    @Deprecated public static final Set<String> jsonNamespaces = namespaces;

    @Deprecated
    public static Set<String> getResourceDomains() {
        return namespaces;
    }

    private static ModContainer minecraft;

    public static List<Path> vanillaRoots() {
        return minecraft == null ? List.of() : minecraft.getRootPaths();
    }

    private static List<ModContainer> sources = List.of();
    private static Set<String> bundled = Set.of();

    static void initialize(ModRegistry registry) {
        minecraft = registry.find("minecraft").orElse(null);
        // Select files independently of their contents. A data-only mod is still a pack source.
        bundled = registry.registrationOrder().stream().filter(registry::isBundled)
                .map(mod -> mod.getMetadata().getId()).collect(java.util.stream.Collectors.toUnmodifiableSet());
        sources = List.copyOf(registry.registrationOrder().stream()
                .filter(mod -> registry.isBundled(mod) || !mod.getMetadata().getType().equals("builtin")
                        || mod.getMetadata().getId().equals(Constants.MOD_ID)).toList());
        for (var mod : sources) {
            String id = mod.getMetadata().getId();
            if (!bundled.contains(id) || mod.findPath(directory(id, "assets")).filter(Files::isDirectory).isPresent())
                registerNamespace(id);
        }
    }

    public static List<ModContainer> resourceSources() {
        return sources;
    }

    private static String directory(String id, String kind) {
        return bundled.contains(id) ? "META-INF/fishloader/builtins/" + id + "/" + kind : kind;
    }

    /** Logical mod roots in registration order, first classpath entry wins within a mod. */
    public static Map<String, List<Path>> packRoots() {
        var result = new LinkedHashMap<String, List<Path>>();
        for (var mod : sources) {
            String id = mod.getMetadata().getId();
            var roots = mod.getRootPaths().stream()
                    .map(root -> root.toAbsolutePath().normalize().resolve(directory(id, "")))
                    .filter(Files::isDirectory).distinct().toList();
            if (!roots.isEmpty()) result.put(id, roots);
        }
        return Collections.unmodifiableMap(result);
    }

    public static Map<String, List<Path>> assetRoots() {
        return roots("assets");
    }

    static Map<String, List<Path>> dataRoots() {
        return roots("data");
    }

    // Both consumers add packs from low to high priority. The first classpath root wins.
    private static Map<String, List<Path>> roots(String kind) {
        var result = new LinkedHashMap<String, List<Path>>();
        for (var entry : packRoots().entrySet()) {
            String id = entry.getKey();
            if (kind.equals("data") && id.equals(Constants.MOD_ID)) continue;
            var paths = entry.getValue().reversed().stream().map(root -> root.resolve(kind))
                    .filter(Files::isDirectory).toList();
            if (!paths.isEmpty()) result.put(id, paths);
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * @deprecated FishLoader automatically registers the mod ID from {@code fish.mod.json}.
     * Place resources under {@code assets/<modid>/}.
     */
    @Deprecated(since = "4.0.1")
    @Environment(EnvType.CLIENT)
    public static void addResourcePackDomain(String namespace) {
        registerNamespace(namespace);
    }

    private static void registerNamespace(String namespace) {
        if (namespace == null || namespace.isBlank() || namespace.equals(".") || namespace.equals("..")
                || namespace.contains("/") || namespace.contains("\\")) {
            throw new IllegalArgumentException("Invalid resource namespace " + namespace);
        }
        namespaces.add(namespace);
    }

    /** @deprecated All registered namespaces support JSON and legacy language files. */
    @Deprecated(since = "4.0.0")
    @Environment(EnvType.CLIENT)
    public static void ableToJsonLang(String namespace) {
        addResourcePackDomain(namespace);
    }

    public static Set<String> getNamespaces() {
        return namespaces;
    }

    /** @deprecated Use getNamespaces(). */
    @Deprecated(since = "4.0.0")
    public static Set<String> getJsonNamespaces() {
        return getNamespaces();
    }
}
