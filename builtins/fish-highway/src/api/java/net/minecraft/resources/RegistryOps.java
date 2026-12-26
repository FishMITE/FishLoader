package net.minecraft.resources;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;

import java.util.Objects;

/** JSON operations scoped to one registry lookup. */
public final class RegistryOps extends JsonOps {
    /** Other formats may share the same frozen registry lookup without converting through JSON. */
    public interface Context {
        RegistryOps registryContext();
    }

    private final HolderLookup.Provider registries;

    private RegistryOps(HolderLookup.Provider registries) {
        super(false);
        this.registries = Objects.requireNonNull(registries);
    }

    public static RegistryOps json(Registry<?>... sources) {
        for (var registry : sources) registry.getTagNames();
        return new RegistryOps(HolderLookup.Provider.create(sources));
    }

    /** Conditions can check entries before tags bind. Individual registries still guard tag reads. */
    public static RegistryOps forLookup(HolderLookup.Provider provider) {
        return new RegistryOps(provider);
    }

    public static <T> DataResult<Registry<T>> lookup(DynamicOps<?> ops, ResourceKey<? extends Registry<T>> key) {
        RegistryOps context = ops instanceof RegistryOps json ? json
                : ops instanceof Context scoped ? scoped.registryContext() : null;
        if (context != null) {
            var registry = context.registries.lookupRegistry(key);
            if (registry.isPresent()) return DataResult.success(registry.get());
        }
        return DataResult.error(() -> "Missing registry context for " + key);
    }
}
