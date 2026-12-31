package org.moddedmite.fishloader.builtin.resource.game;

import net.minecraft.MetadataSection;
import net.minecraft.MetadataSerializer;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourcePack;
import net.xiaoyu233.fml.FishLoader;
import net.xiaoyu233.fml.ModResourceManager;
import org.moddedmite.fishloader.diagnostics.StartupProfiler;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Register each source with the game's per-domain fallback manager once per reload. */
public final class ModResourcePack implements ResourcePack {
    private final String name;
    private final Path root;
    private final Map<String, Path> domains = new LinkedHashMap<>();

    private ModResourcePack(String name, Path root, Set<String> registered) {
        this.name = name;
        this.root = root;
        Path assets = root.resolve("assets");
        if (!Files.isDirectory(assets)) return;
        try (var children = Files.list(assets)) {
            children.filter(Files::isDirectory).sorted().forEach(path -> {
                String domain = path.getFileName().toString();
                if (registered.contains(domain)) domains.put(domain, path);
            });
        } catch (IOException | UncheckedIOException e) {
            FishLoader.LOGGER.warn("Cannot index assets for {} at {}", name, assets, e);
        }
    }

    public Path root() { return root; }

    public static List<ModResourcePack> discover() {
        var registered = Set.copyOf(ModResourceManager.getNamespaces());
        List<ModResourcePack> result = new ArrayList<>();
        for (var mod : ModResourceManager.packRoots().entrySet()) {
            // Native packs mount low to high. The first classpath root has priority.
            for (Path root : mod.getValue().reversed()) {
                var pack = new ModResourcePack(mod.getKey(), root, registered);
                // A filter can hide lower resources without contributing a namespace.
                if (!pack.domains.isEmpty() || Files.isRegularFile(root.resolve("pack.mcmeta"))) result.add(pack);
            }
        }
        return result;
    }

    private Path find(ResourceLocation location) {
        if (!StartupProfiler.active()) return lookup(location);
        long start = System.nanoTime();
        try {
            return lookup(location);
        } finally {
            StartupProfiler.resourceQuery(start);
        }
    }

    private Path lookup(ResourceLocation location) {
        Path root = domains.get(location.getResourceDomain());
        if (root == null) return null;
        Path path = root.resolve(location.getResourcePath()).normalize();
        return path.startsWith(root) && Files.isRegularFile(path) ? path : null;
    }

    @Override
    public boolean resourceExists(ResourceLocation location) { return find(location) != null; }

    @Override
    public InputStream getInputStream(ResourceLocation location) {
        Path path = find(location);
        if (path == null) throw new IllegalArgumentException("Missing resource " + location + " in " + name);
        try {
            // SimpleResource may leave its metadata stream unread for the resource lifetime.
            if (location.getResourcePath().endsWith(".mcmeta")) return new ByteArrayInputStream(Files.readAllBytes(path));
            return Files.newInputStream(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot open " + location + " in " + name, e);
        }
    }

    @Override
    public Set<String> getResourceDomains() { return Collections.unmodifiableSet(domains.keySet()); }
    @Override
    public String getPackName() { return name; }
    @Override
    public MetadataSection getPackMetadata(MetadataSerializer serializer, String section) { return null; }
    @Override
    public BufferedImage getPackImage() { return null; }
}
