package net.minecraft.core;

import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryOps;

@FunctionalInterface
public interface HolderLookup<T> {
    Holder.Reference<T> getOrThrow(ResourceKey<T> key);

    final class Provider {
        private final Map<ResourceKey<?>, Registry<?>> registries;

        Provider(Map<ResourceKey<?>, Registry<?>> registries) {
            this.registries = Map.copyOf(registries);
        }

        @SuppressWarnings("unchecked")
        public <T> Registry<T> registryOrThrow(ResourceKey<? extends Registry<T>> key) {
            var registry = registries.get(key);
            if (registry == null) throw new IllegalArgumentException("Missing registry " + key);
            return (Registry<T>) registry;
        }

        public <T> HolderLookup<T> lookupOrThrow(ResourceKey<? extends Registry<T>> key) {
            Registry<T> registry = registryOrThrow(key);
            return entry -> {
                if (!entry.isFor(key)) throw new IllegalArgumentException("Foreign entry " + entry);
                return registry.getHolder(entry.identifier()).orElseThrow(() -> new IllegalArgumentException("Missing " + entry));
            };
        }

        public RegistryOps jsonOps() { return RegistryOps.json(registries.values().toArray(Registry<?>[]::new)); }
    }
}
