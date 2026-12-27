package org.moddedmite.fishloader.config;

import net.xiaoyu233.fml.config.ConfigRegistry;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Shared by ModConfig and the legacy registration and editor APIs. */
@SuppressWarnings("deprecation")
public final class ConfigRegistries {
    private static final List<ConfigRegistry> registries = new ArrayList<>();

    private ConfigRegistries() {}

    private static final java.util.Set<Path> reserved = new java.util.HashSet<>();

    public static synchronized void reserve(Path file) {
        Path path = file.toAbsolutePath().normalize();
        if (registries.stream().anyMatch(r -> normalizedPath(r).equals(path)) || !reserved.add(path))
            throw new IllegalArgumentException("Two configuration schemas target " + path);
    }

    public static synchronized void add(ConfigRegistry registry) {
        Path path = normalizedPath(registry);
        if (reserved.contains(path)) throw new IllegalArgumentException("Path reserved by Spec: " + path);
        for (ConfigRegistry existing : registries) {
            if (existing.equals(registry)) return;
            if (normalizedPath(existing).equals(path)) {
                throw new IllegalArgumentException("Two configuration schemas target " + path);
            }
        }
        registries.add(registry);
    }

    private static Path normalizedPath(ConfigRegistry registry) {
        return registry.getPathToConfigFile().toPath().toAbsolutePath().normalize();
    }

    public static synchronized List<ConfigRegistry> snapshot() {
        return List.copyOf(registries);
    }

    public static void reloadAll() {
        // Mod callbacks can register more configs while a reload is in progress.
        net.xiaoyu233.fml.config.ConfigAccess.reloadAll(message -> System.getLogger("fish-config").log(System.Logger.Level.INFO, message));
    }
}
