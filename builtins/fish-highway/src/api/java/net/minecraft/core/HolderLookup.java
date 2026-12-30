package net.minecraft.core;

import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Lifecycle;
import java.util.Map;
import net.minecraft.world.flag.FeatureElement;
import net.minecraft.world.flag.FeatureFlagSet;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import net.neoforged.neoforge.common.extensions.HolderLookupRegistryLookupDelegateExtension;
import net.neoforged.neoforge.common.extensions.HolderLookupRegistryLookupExtension;
import net.neoforged.neoforge.common.extensions.IHolderLookupProviderExtension;

public interface HolderLookup<T> extends HolderGetter<T> {
    Stream<Holder.Reference<T>> listElements();

    default Stream<ResourceKey<T>> listElementIds() {
        return this.listElements().map(Holder.Reference::key);
    }

    Stream<HolderSet.Named<T>> listTags();

    default Stream<TagKey<T>> listTagIds() {
        return this.listTags().map(HolderSet.Named::key);
    }

    interface Provider extends HolderGetter.Provider, IHolderLookupProviderExtension {
        Provider EMPTY = create(Stream.empty());
        final class Builtins {
            private static volatile java.util.function.Supplier<Provider> supplier = () -> EMPTY;
        }
        static void bindBuiltins(java.util.function.Supplier<Provider> supplier) {
            Builtins.supplier = java.util.Objects.requireNonNull(supplier);
        }
        static Provider builtins() { return Builtins.supplier.get(); }
        static Provider create(Registry<?>... registries) { return create(java.util.Arrays.stream(registries)); }
        default Provider withFallback(Provider fallback) {
            var all = new java.util.LinkedHashMap<ResourceKey<?>, RegistryLookup<?>>();
            fallback.listRegistries().forEach(r -> all.put(r.key(), r));
            listRegistries().forEach(r -> all.put(r.key(), r));
            return create(all.values().stream());
        }
        @SuppressWarnings("unchecked")
        default <T> Optional<Registry<T>> lookupRegistry(ResourceKey<? extends Registry<T>> key) {
            return lookup(key).filter(Registry.class::isInstance).map(r -> (Registry<T>) r);
        }
        default <T> Registry<T> registryOrThrow(ResourceKey<? extends Registry<T>> key) {
            return lookupRegistry(key).orElseThrow(() -> new IllegalArgumentException("Missing registry " + key));
        }
        default RegistryOps<com.google.gson.JsonElement> jsonOps() {
            return createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        }

        Stream<ResourceKey<? extends Registry<?>>> listRegistryKeys();

        default Stream<HolderLookup.RegistryLookup<?>> listRegistries() {
            return this.listRegistryKeys().map(this::lookupOrThrow);
        }

        @Override
        <T> Optional<? extends HolderLookup.RegistryLookup<T>> lookup(final ResourceKey<? extends Registry<? extends T>> key);

        default <T> HolderLookup.RegistryLookup<T> lookupOrThrow(ResourceKey<? extends Registry<? extends T>> key) {
            return this.lookup(key).orElseThrow(() -> new IllegalStateException("Registry " + key.identifier() + " not found"));
        }


        default HolderLookup.Provider filterFeatures(FeatureFlagSet enabledFeatures) {
            return create(this.listRegistries().map(r -> r.filterFeatures(enabledFeatures)));
        }

        static HolderLookup.Provider create(Stream<HolderLookup.RegistryLookup<?>> lookups) {
            final Map<ResourceKey<? extends Registry<?>>, HolderLookup.RegistryLookup<?>> map = lookups.collect(
                Collectors.toUnmodifiableMap(HolderLookup.RegistryLookup::key, e -> e)
            );
            return new HolderLookup.Provider() {
                @Override
                public Stream<ResourceKey<? extends Registry<?>>> listRegistryKeys() {
                    return map.keySet().stream();
                }

                @Override
                public <T> Optional<HolderLookup.RegistryLookup<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                    return Optional.ofNullable((HolderLookup.RegistryLookup<T>)map.get(key));
                }
            };
        }

        @Override
        default <V> RegistryOps<V> createSerializationContext(DynamicOps<V> parent) {
            return HolderGetter.Provider.super.createSerializationContext(parent);
        }

        default Lifecycle allRegistriesLifecycle() {
            return this.listRegistries().map(HolderLookup.RegistryLookup::registryLifecycle).reduce(Lifecycle.stable(), Lifecycle::add);
        }
    }

    interface RegistryLookup<T> extends HolderLookup<T>, HolderLookupRegistryLookupExtension<T> {
        ResourceKey<? extends Registry<? extends T>> key();

        Lifecycle registryLifecycle();


        default HolderLookup.RegistryLookup<T> filterFeatures(FeatureFlagSet enabledFeatures) {
            return FeatureElement.FILTERED_REGISTRIES.contains(this.key()) ? this.filterElements(t -> !(t instanceof FeatureElement element) || element.isEnabled(enabledFeatures)) : this;
        }

        default HolderLookup.RegistryLookup<T> filterElements(Predicate<T> filter) {
            return new HolderLookup.RegistryLookup.Delegate<T>() {
                @Override
                public HolderLookup.RegistryLookup<T> parent() {
                    return RegistryLookup.this;
                }

                @Override
                public Optional<Holder.Reference<T>> get(ResourceKey<T> id) {
                    return this.parent().get(id).filter(holder -> filter.test(holder.value()));
                }

                @Override
                public Stream<Holder.Reference<T>> listElements() {
                    return this.parent().listElements().filter(e -> filter.test(e.value()));
                }
            };
        }

        interface Delegate<T> extends HolderLookup.RegistryLookup<T>, HolderLookupRegistryLookupDelegateExtension<T> {
            HolderLookup.RegistryLookup<T> parent();

            @Override
            default ResourceKey<? extends Registry<? extends T>> key() {
                return this.parent().key();
            }

            @Override
            default Lifecycle registryLifecycle() {
                return this.parent().registryLifecycle();
            }

            @Override
            default Optional<Holder.Reference<T>> get(ResourceKey<T> id) {
                return this.parent().get(id);
            }

            @Override
            default Stream<Holder.Reference<T>> listElements() {
                return this.parent().listElements();
            }

            @Override
            default Optional<HolderSet.Named<T>> get(TagKey<T> id) {
                return this.parent().get(id);
            }

            @Override
            default Stream<HolderSet.Named<T>> listTags() {
                return this.parent().listTags();
            }

            @Override
            default boolean canSerialize(HolderOwner<T> owner) {
                return this.parent().canSerialize(owner);
            }
        }
    }
}
