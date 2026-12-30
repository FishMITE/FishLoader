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
        return build(parent, net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE);
    }

    private static <T> void bind(MappedRegistry<T> registry, net.minecraft.server.packs.resources.ResourceManager resources) {
        var elements = net.minecraft.tags.TagLoader.ElementLookup.fromWritableRegistry(registry);
        registry.bindTags(net.minecraft.tags.TagLoader.loadTagsForRegistry(resources, registry.key(), elements));
    }

    public HolderLookup.Provider build(HolderLookup.Provider parent, net.minecraft.server.packs.resources.ResourceManager resources) {
        Map<ResourceKey<?>, Registry<?>> registries = new LinkedHashMap<>();
        entries.values().forEach(e -> e.create(registries, parent));
        entries.values().forEach(e -> e.populate(registries, parent));
        for (var registry : registries.values()) {
            var mapped = (MappedRegistry<?>) registry;
            mapped.bindAllTagsToEmpty();
            bind(mapped, resources);
            mapped.freeze();
        }
        return HolderLookup.Provider.create(registries.values().toArray(Registry<?>[]::new)).withFallback(parent);
    }

    private record Entry<T>(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap) {
        void create(Map<ResourceKey<?>, Registry<?>> all, HolderLookup.Provider parent) {
            var registry = new MappedRegistry<>(key);
            // Copy parent entries for registries extended by a subpack so lookups see both layers.
            parent.lookupRegistry(key).ifPresent(existing -> {
                for (var id : existing.keySet()) {
                    registry.register(ResourceKey.create(key, id), existing.getValueOrThrow(id), net.minecraft.core.RegistrationInfo.BUILT_IN);
                }
            });
            all.put(key, registry);
        }

        @SuppressWarnings("unchecked")
        void populate(Map<ResourceKey<?>, Registry<?>> all, HolderLookup.Provider parent) {
            var target = (MappedRegistry<T>) all.get(key);
            bootstrap.accept(new BootstrapContext<T>() {
                public Holder.Reference<T> register(ResourceKey<T> name, T value) {
                    return target.register(name, value, RegistrationInfo.BUILT_IN);
                }
                public <U> net.minecraft.core.HolderGetter<U> lookup(ResourceKey<? extends Registry<U>> registry) {
                    var source = (MappedRegistry<U>) all.get(registry);
                    if (source != null) return source.createRegistrationLookup();
                    var inherited = parent.lookupRegistry(registry);
                    if (inherited.isPresent()) {
                        return inherited.get();
                    }
                    throw new IllegalArgumentException("Missing registry " + registry);
                }
            });
        }
    }
}
