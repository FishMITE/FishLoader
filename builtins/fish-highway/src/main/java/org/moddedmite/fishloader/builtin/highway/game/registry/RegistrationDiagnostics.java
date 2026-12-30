package org.moddedmite.fishloader.builtin.highway.game.registry;

import org.moddedmite.fishloader.builtin.highway.api.diagnostics.HighwayDebug;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredHolder;

/** One startup on the registration thread. Never use reports as input for slot allocation. */
public final class RegistrationDiagnostics {
    private record Declaration(String registry, String id, String mod, String source) {}
    private record Read(String from, String target, boolean bound) {}
    private static final Map<DeferredHolder<?, ?>, Declaration> declarations = new IdentityHashMap<>();
    private static final Set<Read> reads = new LinkedHashSet<>();
    private static final ScopedValue<ResourceKey<?>> CURRENT = ScopedValue.newInstance();
    private static List<Registry<?>> tables = List.of();

    private RegistrationDiagnostics() {}

    static void begin(List<Registry<?>> registries) { tables = List.copyOf(registries); }

    static void declare(String owner, DeferredHolder<?, ?> holder) {
        declarations.put(holder, new Declaration(holder.key().registry().toString(),
                holder.getId().toString(), owner, holder.declarationSource()));
    }

    public static Map<String,String> owners(Registry<?> registry) {
        String name = registry.key().identifier().toString();
        var owners = new HashMap<String,String>();
        for (var entry : declarations.values())
            if (entry.registry.equals(name)) owners.put(entry.id, entry.mod);
        return owners;
    }

    static String describe(DeferredHolder<?, ?> holder) {
        if (holder == null) return "existing registry entry";
        var entry = declarations.get(holder);
        return entry.mod + " at " + entry.source;
    }

    public static void publish(DeferredHolder<?, ?> holder, Runnable action) {
        try {
            ScopedValue.where(CURRENT, holder.key()).run(action);
        } catch (RuntimeException failure) {
            // Report the failed edge without changing the exception observed by the factory.
            String context = reads.stream().filter(read -> !read.bound && read.from.equals(holder.key().toString()))
                    .map(read -> (read.from.equals(read.target) ? "Circular reference " : "Unbound dependency ")
                            + read.from + " -> " + read.target)
                    .collect(java.util.stream.Collectors.joining(", "));
            throw new IllegalStateException("Deferred registration failed for " + holder.key()
                    + " by " + describe(holder) + (context.isEmpty() ? "" : ": " + context), failure);
        }
    }

    public static void read(ResourceKey<?> key, boolean bound) {
        if (!CURRENT.isBound()) return;
        var from = CURRENT.get();
        reads.add(new Read(from.toString(), key.toString(), bound));
    }

    static void finish(String phase, Throwable failure) {
        try {
            if (!HighwayDebug.REGISTRIES.enabled() && failure == null) return;
            var dir = Files.createDirectories(Path.of("debug/registries"));
            var gson = new GsonBuilder().setPrettyPrinting().create();
            var index = new TreeMap<String, Object>();
            for (var registry : tables) index.put(registry.key().identifier().toString(), entries(registry));
            var errors = new ArrayList<String>();
            var visited = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
            for (var cause = failure; cause != null && visited.add(cause); cause = cause.getCause())
                errors.add(cause.toString());
            Files.writeString(dir.resolve("deferred.json"), gson.toJson(declarations.values()));
            Files.writeString(dir.resolve("dependencies.json"), gson.toJson(reads));
            Files.writeString(dir.resolve("conflicts.json"), gson.toJson(Map.of("phase", phase, "errors", errors)));
            Files.writeString(dir.resolve("index.json"), gson.toJson(index));
        } catch (IOException | RuntimeException error) {
            System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Registry diagnostics unavailable", error);
        } finally {
            tables = List.of();
            declarations.clear();
            reads.clear();
        }
    }

    private static <T> Map<String, Integer> entries(Registry<T> registry) {
        var entries = new TreeMap<String, Integer>();
        for (var key : registry.keySet()) entries.put(key.toString(), registry.getId(registry.getValueOrThrow(key)));
        return entries;
    }
}
