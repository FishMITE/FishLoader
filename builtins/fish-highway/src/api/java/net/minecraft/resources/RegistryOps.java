package net.minecraft.resources;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Registry;

import java.util.HashMap;
import java.util.Map;

/** JSON operations scoped to one snapshot of tag-ready registries. */
public final class RegistryOps extends JsonOps {
    /** Other formats may share the same frozen registry lookup without converting through JSON. */
    public interface Context {
        RegistryOps registryContext();
    }

    private final Map<ResourceKey<?>, Registry<?>> registries = new HashMap<>();

    private RegistryOps(Registry<?>... sources) {
        super(false);
        for (var registry : sources) {
            registry.getTagNames(); // MappedRegistry rejects access until freeze and tag binding.
            if (registries.putIfAbsent(registry.key(), registry) != null) {
                throw new IllegalArgumentException("Duplicate registry " + registry.key());
            }
        }
    }

    public static RegistryOps json(Registry<?>... sources) {
        return new RegistryOps(sources);
    }

    @SuppressWarnings("unchecked")
    public static <T> DataResult<Registry<T>> lookup(DynamicOps<?> ops, ResourceKey<? extends Registry<T>> key) {
        RegistryOps context = ops instanceof RegistryOps json ? json
                : ops instanceof Context scoped ? scoped.registryContext() : null;
        if (context != null && context.registries.containsKey(key)) {
            return DataResult.success((Registry<T>) context.registries.get(key));
        }
        return DataResult.error(() -> "Missing registry context for " + key);
    }
}
