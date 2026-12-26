package net.minecraft.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryOps;

@FunctionalInterface
public interface HolderLookup<T> {
    Holder.Reference<T> getOrThrow(ResourceKey<T> key);

    final class Provider {
        public static final Provider EMPTY = new Provider(Map.of());
        private static volatile java.util.function.Supplier<Provider> builtinSupplier = () -> EMPTY;
        private final Map<ResourceKey<?>, Registry<?>> registries;

        Provider(Map<ResourceKey<?>, Registry<?>> registries) {
            this.registries = Map.copyOf(registries);
        }

        public static void bindBuiltins(java.util.function.Supplier<Provider> supplier) {
            builtinSupplier = java.util.Objects.requireNonNull(supplier, "supplier");
        }

        public static Provider builtins() {
            return builtinSupplier.get();
        }

        public Provider withFallback(Provider fallback) {
            var all = new LinkedHashMap<>(fallback.registries);
            all.putAll(registries);
            return new Provider(all);
        }

        public static Provider create(Registry<?>... registries) {
            var map = new LinkedHashMap<ResourceKey<?>, Registry<?>>();
            for (var registry : registries) {
                if (map.putIfAbsent(registry.key(), registry) != null) {
                    throw new IllegalArgumentException("Duplicate registry " + registry.key());
                }
            }
            return new Provider(map);
        }

        @SuppressWarnings("unchecked")
        public <T> Optional<Registry<T>> lookupRegistry(ResourceKey<? extends Registry<T>> key) {
            return Optional.ofNullable((Registry<T>) registries.get(key));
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
