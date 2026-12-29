package org.moddedmite.fishloader.config;

import net.xiaoyu233.fml.config.ConfigEntry;
import net.xiaoyu233.fml.config.ConfigLoadResult;
import net.xiaoyu233.fml.config.ConfigRegistry;
import net.xiaoyu233.fml.config.ConfigRoot;

import com.google.gson.JsonElement;
import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Management views are scoped to a single load. Never register these as legacy files. */
@SuppressWarnings("deprecation")
public final class ConfigAccess {
    private ConfigAccess() {}
    private static final List<View> views = new CopyOnWriteArrayList<>();
    private static final Queue<Runnable> client = new ConcurrentLinkedQueue<>();
    private static final Queue<Runnable> server = new ConcurrentLinkedQueue<>();

    private static final class View extends ConfigRegistry {
        final ModConfigSpec spec;
        final Path file;
        final boolean synced;

        View(ModConfigSpec spec, Path file, ConfigRoot root, boolean synced) {
            super(root, file.getFileName().toFile());
            this.spec = spec;
            this.file = file;
            this.synced = synced;
        }

        @Override public File getPathToConfigFile() { return file.toFile(); }
        @Override public void saveConfig() { throw new UnsupportedOperationException("Use saveEdits"); }
        @Override public ConfigLoadResult saveEdits(Map<ConfigEntry<?>, JsonElement> edits) throws IOException {
            spec.edit(this, edits);
            return new ConfigLoadResult(file, true, spec.pendingRestarts() > 0, null);
        }
        @Override public ConfigLoadResult load() {
            if (views.stream().noneMatch(v -> v == this)) throw new IllegalStateException("Configuration closed");
            spec.reload();
            return new ConfigLoadResult(file, false, spec.pendingRestarts() > 0, null);
        }
    }

    public static ConfigRegistry attach(ModConfigSpec spec, Path file, ConfigRoot root, boolean synced) {
        var view = new View(spec, file, root, synced);
        views.add(view);
        return view;
    }

    public static void detach(ConfigRegistry view) { views.removeIf(v -> v == view); }

    /** Only legacy files with a known owner. Registrations outside an entrypoint remain in files(). */
    public static List<ConfigRegistry> legacyFiles(String modId) {
        return ConfigRegistries.legacyFiles(modId);
    }

    private static volatile java.util.function.BooleanSupplier privateWorld = () -> false;

    public static void localWorld(java.util.function.BooleanSupplier editable) {
        privateWorld = editable;
    }

    static <T> CompletableFuture<T> submitLocalWorld(Callable<T> action) {
        var future = new CompletableFuture<T>();
        server.add(() -> {
            if (future.isDone()) return;
            try {
                if (!privateWorld.getAsBoolean()) throw new IllegalStateException("World is no longer private");
                future.complete(action.call());
            } catch (Exception failure) { future.completeExceptionally(failure); }
        });
        return future.orTimeout(15, TimeUnit.SECONDS);
    }

    /** Remote and LAN server files remain unavailable in the client editor. */
    public static Optional<ConfigRegistry> clientFile(ModConfigSpec spec) {
        return views.stream().filter(v -> v.spec == spec && (!v.synced || privateWorld.getAsBoolean()))
                .map(ConfigRegistry.class::cast).findFirst();
    }

    public static List<ConfigRegistry> files() {
        var all = new ArrayList<>(ConfigRegistries.snapshot());
        all.addAll(views);
        return List.copyOf(all);
    }

    public static void reloadAll() {
        // Mod callbacks can register more configs while a reload is in progress.
        reloadAll(message -> System.getLogger("fish-config").log(System.Logger.Level.INFO, message));
    }

    public static void reloadAll(Consumer<String> report) {
        for (var file : files()) {
            String name = file.getPathToConfigFile().getName();
            String result;
            try {
                var load = file.load();
                result = !load.successful() ? "失败 " + load.error().getMessage()
                        : load.restartRequired() ? "已重载，部分设置待重启" : "已重载";
            } catch (RuntimeException ex) {
                result = "失败 " + ex.getMessage();
            }
            report.accept(name + " " + result);
        }
    }

    public static CompletableFuture<Boolean> submit(ConfigRegistry file, Map<ConfigEntry<?>, JsonElement> edits) {
        var queue = file instanceof View view && view.synced ? server : client;
        var batch = Map.copyOf(edits);
        var future = new CompletableFuture<Boolean>();
        queue.add(() -> {
            if (future.isDone()) return;
            try { future.complete(file.saveEdits(batch).restartRequired()); }
            catch (IOException | RuntimeException ex) { future.completeExceptionally(ex); }
        });
        return future.orTimeout(15, TimeUnit.SECONDS);
    }

    public static void tick(boolean dedicatedOrIntegrated) {
        var queue = dedicatedOrIntegrated ? server : client;
        for (Runnable job; (job = queue.poll()) != null;) job.run();
    }
}
