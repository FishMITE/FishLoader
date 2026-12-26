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
        Map<ResourceKey<?>,Registry<?>> registries = new LinkedHashMap<>();
        entries.values().forEach(e -> e.create(registries));
        entries.values().forEach(e -> e.populate(registries));
        for (var registry : registries.values()) {
            var mapped = (MappedRegistry<?>) registry;
            mapped.freeze();
            mapped.bindTags(Map.of());
        }
        return new HolderLookup.Provider(registries);
    }

    private record Entry<T>(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap) {
        void create(Map<ResourceKey<?>,Registry<?>> all) { all.put(key,new MappedRegistry<>(key)); }

        @SuppressWarnings("unchecked")
        void populate(Map<ResourceKey<?>,Registry<?>> all) {
            var target = (MappedRegistry<T>) all.get(key);
            bootstrap.accept(new BootstrapContext<T>() {
                public Holder.Reference<T> register(ResourceKey<T> name, T value) {
                    target.register(name,value);
                    return target.reserve(name);
                }
                public <U> HolderLookup<U> lookup(ResourceKey<? extends Registry<U>> registry) {
                    var source = (MappedRegistry<U>) all.get(registry);
                    if (source == null) throw new IllegalArgumentException("Missing registry " + registry);
                    return source::reserve;
                }
            });
        }
    }
}
