package net.minecraft.core;

import com.mojang.datafixers.DataFixUtils;
import com.mojang.serialization.DynamicOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;

import net.neoforged.neoforge.common.extensions.HolderGetterExtension;
import net.neoforged.neoforge.common.extensions.HolderGetterProviderExtension;

public interface HolderGetter<T> extends HolderOwner<T>, HolderGetterExtension<T> {
    Optional<Holder.Reference<T>> get(final ResourceKey<T> id);

    default Holder.Reference<T> getOrThrow(ResourceKey<T> id) {
        return this.get(id).orElseThrow(() -> new IllegalStateException("Missing element " + id));
    }

    Optional<HolderSet.Named<T>> get(final TagKey<T> id);

    default HolderSet.Named<T> getOrThrow(TagKey<T> id) {
        return this.get(id).orElseThrow(() -> new IllegalStateException("Missing tag " + id));
    }

    default Optional<Holder<T>> getRandomElementOf(TagKey<T> tag, RandomSource random) {
        return this.get(tag).flatMap(holderSet -> holderSet.getRandomElement(random));
    }

    default Iterable<Holder<T>> getTagOrEmpty(TagKey<T> id) {
        return DataFixUtils.orElse(this.get(id), List.of());
    }

    interface Provider extends HolderGetterProviderExtension {
        <T> Optional<? extends HolderGetter<T>> lookup(final ResourceKey<? extends Registry<? extends T>> key);

        default <T> HolderGetter<T> lookupOrThrow(ResourceKey<? extends Registry<? extends T>> key) {
            return (HolderGetter<T>)this.lookup(key).orElseThrow(() -> new IllegalStateException("Registry " + key.identifier() + " not found"));
        }

        default <T> Optional<Holder.Reference<T>> get(ResourceKey<T> id) {
            return this.lookup(id.registryKey()).flatMap(l -> l.get(id));
        }

        default <T> Holder.Reference<T> getOrThrow(ResourceKey<T> id) {
            return this.lookup(id.registryKey()).flatMap(l -> l.get(id)).orElseThrow(() -> new IllegalStateException("Missing element " + id));
        }

        default <T> Optional<HolderSet.Named<T>> get(TagKey<T> id) {
            return this.lookup(id.registry()).flatMap(l -> l.get(id));
        }

        default <T> HolderSet.Named<T> getOrThrow(TagKey<T> id) {
            return this.lookup(id.registry()).flatMap(l -> l.get(id)).orElseThrow(() -> new IllegalStateException("Missing tag " + id));
        }

        default <V> RegistryOps<V> createSerializationContext(DynamicOps<V> parent) {
            return RegistryOps.create(parent, this);
        }

        default HolderGetter.Provider withFallback(HolderGetter.Provider fallback) {
            return new HolderGetter.Provider() {
                @Override
                public <T> Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                    Optional<? extends HolderGetter<T>> primary = Provider.this.lookup(key);
                    return primary.isPresent() ? primary : fallback.lookup(key);
                }
            };
        }
    }
}
