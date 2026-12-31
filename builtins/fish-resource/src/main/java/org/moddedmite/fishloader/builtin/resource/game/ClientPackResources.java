package org.moddedmite.fishloader.builtin.resource.game;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;
import net.minecraft.DefaultResourcePack;
import net.minecraft.FileResourcePack;
import net.minecraft.FolderResourcePack;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourcePack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.FileUtil;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.resource.game.mixin.FolderPackAccess;
import org.moddedmite.fishloader.builtin.resource.game.mixin.ZipPackAccess;

/** One borrowed R196 pack per layer. Never query the combined native manager here. */
public final class ClientPackResources extends AbstractPackMetadataResources implements PackResources {
    public interface ExternalAssets {
        Set<?> fishloader$externalAssets();
    }

    private final ResourcePack pack;
    private final Set<String> namespaces;
    private final Path root;
    private final ZipFile zip;
    private final Map<String, List<Identifier>> external = new HashMap<>();

    public static List<PackResources> wrap(List<ResourcePack> packs) {
        net.minecraft.SharedConstants.tryDetectVersion();
        var layers = new ArrayList<PackResources>();
        var ids = new HashSet<String>();
        for (var pack : packs) {
            String name = pack.getPackName();
            String id = name;
            for (int i = 2; !ids.add(id); i++) id = name + "#" + i;
            layers.add(new ClientPackResources(id, pack));
        }
        return List.copyOf(layers);
    }

    ClientPackResources(String id, ResourcePack pack) {
        super(id, pack instanceof DefaultResourcePack ? Optional.of(KnownPack.vanilla("core")) : Optional.empty());
        this.pack = pack;
        var domains = new HashSet<String>();
        for (Object domain : pack.getResourceDomains()) {
            if (domain instanceof String name && FileUtil.isValidPathSegment(name)) domains.add(name);
        }
        namespaces = Set.copyOf(domains);
        root = switch (pack) {
            case ModResourcePack mod -> mod.root();
            case FolderResourcePack folder -> ((FolderPackAccess) folder).fishloader$packFile().toPath();
            default -> null;
        };
        if (pack instanceof ExternalAssets vanilla) {
            for (var key : vanilla.fishloader$externalAssets()) {
                var location = Identifier.tryParse(key.toString());
                if (location != null) external.computeIfAbsent(location.getNamespace(), _ -> new ArrayList<>()).add(location);
            }
        }
        ZipFile archive = null;
        if (pack instanceof FileResourcePack file) {
            try {
                archive = ((ZipPackAccess) file).fishloader$zip();
            } catch (IOException e) {
                System.getLogger("fish-resource").log(System.Logger.Level.WARNING, "Cannot open " + id, e);
            }
        } else if (root == null && !(pack instanceof DefaultResourcePack)) {
            System.getLogger("fish-resource").log(System.Logger.Level.WARNING,
                    "Pack " + id + " only supports direct lookup, no resource enumeration");
        }
        zip = archive;
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? namespaces : Set.of();
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        FileUtil.validatePath(path);
        if (pack instanceof DefaultResourcePack && path.length == 1 && PACK_META.equals(path[0])) {
            return Loader.getInstance().getModContainer("minecraft").orElseThrow().findPath(PACK_META)
                    .map(IoSupplier::create).orElse(null);
        }
        return file(String.join("/", path));
    }

    private IoSupplier<InputStream> file(String name) {
        if (zip != null) {
            var entry = zip.getEntry(name);
            return entry == null || entry.isDirectory() ? null : IoSupplier.create(zip, entry);
        }
        if (root == null) return null;
        Path path = root.resolve(name);
        if (!Files.isRegularFile(path) || !PathPackResources.validatePath(path)) return null;
        return () -> {
            if (!path.toRealPath().startsWith(root.toRealPath())) throw new IOException("Outside " + packId() + ": " + name);
            return Files.newInputStream(path);
        };
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        if (!getNamespaces(type).contains(id.getNamespace()) || FileUtil.decomposePath(id.getPath()).isError()) return null;
        var result = lookup(id.getNamespace(), id.getPath());
        if (result != null || !id.getPath().startsWith("lang/")) return result;
        // R196 filenames are case-sensitive. Keep the filter and lookup identifier lowercase.
        String path = id.getPath();
        int suffix = path.lastIndexOf('.');
        if (suffix <= 5 || !(path.endsWith(".lang") || path.endsWith(".json"))) return null;
        String code = path.substring(5, suffix);
        String legacy = legacyCode(code);
        return legacy.equals(code) ? null : lookup(id.getNamespace(), "lang/" + legacy + path.substring(suffix));
    }

    public static String legacyCode(String code) {
        if (code.equals("mite")) return "MITE";
        int split = code.indexOf('_');
        if (split <= 0 || code.length() != split + 3) return code;
        return code.substring(0, split + 1) + code.substring(split + 1).toUpperCase(Locale.ROOT);
    }

    private IoSupplier<InputStream> lookup(String namespace, String path) {
        if (root != null || pack instanceof FileResourcePack) return file("assets/" + namespace + "/" + path);
        var location = new ResourceLocation(namespace, path, false);
        return pack.resourceExists(location) ? () -> pack.getInputStream(location) : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
        if (!getNamespaces(type).contains(namespace)) return;
        var parts = directory.isEmpty() ? List.<String>of() : FileUtil.decomposePath(directory).result().orElse(null);
        if (parts == null) return;
        String prefix = directory.isEmpty() ? "" : directory + "/";
        var seen = new HashSet<Identifier>();
        java.util.function.Consumer<Identifier> emit = id -> {
            if (id == null || !namespace.equals(id.getNamespace()) || !id.getPath().startsWith(prefix) || !seen.add(id)) return;
            var stream = getResource(type, id);
            if (stream != null) output.accept(id, stream);
        };
        if (root != null) {
            PathPackResources.listPath(namespace, root.resolve("assets").resolve(namespace), parts, (id, _) -> emit.accept(id));
        } else if (zip != null) {
            String base = "assets/" + namespace + "/";
            String start = base + prefix;
            zip.stream().filter(entry -> !entry.isDirectory() && entry.getName().startsWith(start))
                    .forEach(entry -> emit.accept(Identifier.tryBuild(namespace, entry.getName().substring(base.length()))));
        } else if (pack instanceof ExternalAssets) {
            if ("minecraft".equals(namespace)) {
                for (var game : Loader.getInstance().getModContainer("minecraft").orElseThrow().getRootPaths())
                    PathPackResources.listPath(namespace, game.resolve("assets/minecraft"), parts, (id, _) -> emit.accept(id));
            }
            external.getOrDefault(namespace, List.of()).forEach(emit);
        }
    }

    @Override
    public void close() {
        // The native repository owns the ZIP and mounted roots.
    }
}
