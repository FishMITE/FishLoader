package net.minecraft.core.registries.codec;

import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;

import java.util.function.Function;

/** References only. The same declaration can serve multiple registry snapshots. */
public final class RegistryFixedCodec {
    private RegistryFixedCodec() {}

    public static <T> Codec<Holder<T>> create(ResourceKey<? extends Registry<T>> key) {
        return scoped(key, Registry::holderByNameCodec);
    }

    public static <T, V> Codec<V> scoped(ResourceKey<? extends Registry<T>> key,
                                          Function<Registry<T>, Codec<V>> factory) {
        return new Codec<>() {
            public <U> DataResult<Pair<V, U>> decode(DynamicOps<U> ops, U input) {
                return RegistryOps.lookup(ops, key).flatMap(r -> factory.apply(r).decode(ops, input));
            }

            public <U> DataResult<U> encode(V value, DynamicOps<U> ops, U prefix) {
                return RegistryOps.lookup(ops, key).flatMap(r -> factory.apply(r).encode(value, ops, prefix));
            }
        };
    }
}
