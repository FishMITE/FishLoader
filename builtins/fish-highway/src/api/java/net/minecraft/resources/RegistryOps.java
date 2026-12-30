package net.minecraft.resources;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.HolderLookup;
import net.minecraft.util.ExtraCodecs;

public class RegistryOps<T> extends DelegatingOps<T> {
    public final HolderGetter.Provider getterProvider;

    public static <T> RegistryOps<T> create(DynamicOps<T> parent, HolderGetter.Provider getterProvider) {
        return new RegistryOps<>(parent, getterProvider);
    }

    public static <T> Dynamic<T> injectRegistryContext(Dynamic<T> dynamic, HolderGetter.Provider lookupProvider) {
        return new Dynamic<>(lookupProvider.createSerializationContext(dynamic.getOps()), dynamic.getValue());
    }

    protected RegistryOps(DynamicOps<T> parent, HolderGetter.Provider getterProvider) {
        super(parent);
        this.getterProvider = getterProvider;
    }

    /// Neo: add copy constructor for wrapping an incoming [RegistryOps] in a custom subclass
    protected RegistryOps(RegistryOps<T> other) {
        super(other);
        this.getterProvider = other.getterProvider;
    }

    public <U> RegistryOps<U> withParent(DynamicOps<U> parent) {
        return (RegistryOps<U>)(parent == this.delegate ? this : new RegistryOps<>(parent, this.getterProvider));
    }

    public <E> Optional<? extends HolderGetter<E>> getter(ResourceKey<? extends Registry<? extends E>> registryKey) {
        return this.getterProvider.lookup(registryKey);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        } else if (obj != null && this.getClass() == obj.getClass()) {
            RegistryOps<?> ops = (RegistryOps<?>)obj;
            return this.delegate.equals(ops.delegate) && this.getterProvider.equals(ops.getterProvider);
        } else {
            return false;
        }
    }

    @Override
    public int hashCode() {
        return this.delegate.hashCode() * 31 + this.getterProvider.hashCode();
    }

    public static <E, O> RecordCodecBuilder<O, E> retrieveRegistryContext(Function<RegistryOps<?>, DataResult<E>> getter) {
        return ExtraCodecs.retrieveContext(
                ops -> ops instanceof RegistryOps<?> registryOps ? getter.apply(registryOps) : DataResult.error(() -> "Not a registry ops")
            )
            .forGetter(var0 -> null);
    }

    public static <O> RecordCodecBuilder<O, HolderGetter.Provider> retrieveGetterProvider() {
        return retrieveRegistryContext(registryOps -> DataResult.success(registryOps.getterProvider, Lifecycle.stable()));
    }

    public static <E, O> RecordCodecBuilder<O, HolderGetter<E>> retrieveGetter(ResourceKey<? extends Registry<? extends E>> registryKey) {
        return retrieveRegistryContext(
            registryOps -> registryOps.getterProvider
                .lookup(registryKey)
                .map(r -> DataResult.success((HolderGetter<E>)r, Lifecycle.stable()))
                .orElseGet(() -> DataResult.error(() -> "Unknown registry: " + registryKey))
        );
    }

    public static <E, O> RecordCodecBuilder<O, Holder.Reference<E>> retrieveElement(ResourceKey<E> key) {
        ResourceKey<? extends Registry<E>> registryKey = ResourceKey.createRegistryKey(key.registry());
        return retrieveRegistryContext(
            registryOps -> registryOps.getterProvider
                .lookup(registryKey)
                .flatMap(r -> r.get(key))
                .map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "Can't find value: " + key))
        );
    }

    public interface Context {
        RegistryOps<?> registryContext();
    }

    public static RegistryOps<com.google.gson.JsonElement> json(Registry<?>... sources) {
        return forLookup(HolderLookup.Provider.create(sources));
    }

    public static RegistryOps<com.google.gson.JsonElement> forLookup(HolderLookup.Provider provider) {
        return create(com.mojang.serialization.JsonOps.INSTANCE, provider);
    }

    public static <T> DataResult<Registry<T>> lookup(DynamicOps<?> ops, ResourceKey<? extends Registry<T>> key) {
        RegistryOps<?> context = ops instanceof RegistryOps<?> json ? json
                : ops instanceof Context scoped ? scoped.registryContext() : null;
        if (context != null) {
            var registry = context.getter(key).filter(Registry.class::isInstance).map(r -> (Registry<T>) r);
            if (registry.isPresent()) return DataResult.success(registry.get());
        }
        return DataResult.error(() -> "Missing registry context for " + key);
    }
}
