package net.minecraft.data;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.List;
import net.neoforged.neoforge.common.conditions.ICondition;
import java.util.HashSet;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import java.util.LinkedHashMap;
import java.util.Map;

public final class DataGenerator {
    private record Registration(DataProvider provider, Path subpackPrefix) {}

    private final Set<String> complete = new HashSet<>();
    private final PackOutput output;
    private final Map<String, Registration> providers = new LinkedHashMap<>();
    private final ExistingFileHelper existing;
    public DataGenerator(PackOutput output) { this(output, new ExistingFileHelper(java.util.List.of())); }
    public DataGenerator(PackOutput output, ExistingFileHelper existing) {
        this.output = output;
        this.existing = existing;
    }
    public ExistingFileHelper getExistingFileHelper() { return existing; }
    public PackOutput getPackOutput() { return output; }
    public <T extends DataProvider> T addProvider(String scope, T provider) {
        return addProvider(scope, null, provider);
    }
    public <T extends DataProvider> T addProvider(String scope, Path subpackPrefix, T provider) {
        String id = scope + "/" + provider.getName();
        if (providers.putIfAbsent(id, new Registration(provider, subpackPrefix)) != null)
            throw new IllegalArgumentException("Duplicate provider " + id);
        return provider;
    }

    /** Only an entrypoint which enumerated every provider for this mod and side may declare it complete. */
    public void completeScope(String scope) {
        if (!scope.matches("[a-z0-9_-]+/(client|server)")) throw new IllegalArgumentException(scope);
        complete.add(scope + "/");
    }

    private CachedOutput tracking(String owner, Path subpackPrefix, CachedOutput delegate, List<ICondition> conditions) {
        return new CachedOutput() {
            public CachedOutput withConditions(List<ICondition> extra) {
                return extra.isEmpty() ? this : tracking(owner, subpackPrefix, delegate,
                        java.util.stream.Stream.concat(conditions.stream(), extra.stream()).toList());
            }
            public void writeIfNeeded(Path path, byte[] bytes) { delegate.writeIfNeeded(path, bytes); }
            public void file(Identifier source, String field, Path path) {
                existing.file(owner + " " + source + " " + field, path, conditions, subpackPrefix);
            }
            public void file(ExistingFileHelper files, Identifier source, String field, Path path) {
                if (files != existing) files.require(path);
                file(source, field, path);
            }
            public void registry(Identifier source, String field, String registry, Identifier id, boolean tag, boolean optional) {
                existing.registry(owner + " " + source + " " + field, registry, id, tag, optional, conditions);
            }
        };
    }

    public void run(boolean check) throws IOException {
        var cache = new HashCache(output);
        existing.resetReferences();
        providers.forEach((id, reg) -> {
            try {
                reg.provider().run(tracking(id, reg.subpackPrefix(), cache.forProvider(id), List.of())).join();
            } catch (java.util.concurrent.CompletionException e) {
                if (e.getCause() instanceof RuntimeException runtime) throw runtime;
                throw e;
            }
        });
        existing.validate(output, cache.generated());
        cache.finish(providers.keySet(), complete, check);
    }
}
