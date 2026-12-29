package net.minecraft.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;

public final class RegistrySetBuilder {
    private final Map<ResourceKey<?>,Entry<?>> entries = new LinkedHashMap<>();

    public <T> RegistrySetBuilder add(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap) {
        if (entries.putIfAbsent(key,new Entry<>(key,bootstrap)) != null)
            throw new IllegalArgumentException("Duplicate registry " + key);
        return this;
    }

    public HolderLookup.Provider build() {
        return build(HolderLookup.Provider.EMPTY);
    }

    public HolderLookup.Provider build(HolderLookup.Provider parent) {
        Map<ResourceKey<?>, Registry<?>> registries = new LinkedHashMap<>();
        entries.values().forEach(e -> e.create(registries, parent));
        entries.values().forEach(e -> e.populate(registries, parent));
        for (var registry : registries.values()) {
            var mapped = (MappedRegistry<?>) registry;
            mapped.freeze();
            mapped.bindTags(Map.of());
        }
        return new HolderLookup.Provider(registries).withFallback(parent);
    }

    private record Entry<T>(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap) {
        void create(Map<ResourceKey<?>, Registry<?>> all, HolderLookup.Provider parent) {
            var registry = new MappedRegistry<>(key);
            // Copy parent entries for registries extended by a subpack so lookups see both layers.
            parent.lookupRegistry(key).ifPresent(existing -> {
                for (var id : existing.keySet()) {
                    registry.register(ResourceKey.create(key, id), existing.getValueOrThrow(id));
                }
            });
            all.put(key, registry);
        }

        @SuppressWarnings("unchecked")
        void populate(Map<ResourceKey<?>, Registry<?>> all, HolderLookup.Provider parent) {
            var target = (MappedRegistry<T>) all.get(key);
            bootstrap.accept(new BootstrapContext<T>() {
                public Holder.Reference<T> register(ResourceKey<T> name, T value) {
                    target.register(name, value);
                    return target.reserve(name);
                }
                public <U> HolderLookup<U> lookup(ResourceKey<? extends Registry<U>> registry) {
                    var source = (MappedRegistry<U>) all.get(registry);
                    if (source != null) return source::reserve;
                    var inherited = parent.lookupRegistry(registry);
                    if (inherited.isPresent()) {
                        return ref -> inherited.get().getHolder(ref.identifier())
                                .orElseThrow(() -> new IllegalArgumentException("Missing " + ref));
                    }
                    throw new IllegalArgumentException("Missing registry " + registry);
                }
            });
        }
    }
}
