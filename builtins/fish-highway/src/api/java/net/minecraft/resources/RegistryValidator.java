package net.minecraft.resources;

import java.util.Map;
import net.minecraft.core.Registry;

@FunctionalInterface
public interface RegistryValidator<T> {
    void validate(Registry<T> registry, Map<ResourceKey<?>, Exception> loadingErrors);

    static <T> RegistryValidator<T> none() {
        return (registry, errors) -> {};
    }

    static <T> RegistryValidator<T> nonEmpty() {
        return (registry, errors) -> {
            if (registry.size() == 0)
                errors.put(registry.key(), new IllegalStateException("Registry must be non-empty: " + registry.key().identifier()));
        };
    }
}
