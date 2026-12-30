package net.neoforged.neoforge.registries;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

/** The key is available during declaration. Only successful publication binds the value. */
public class DeferredHolder<R, T extends R> extends Holder.Reference<R> implements Supplier<T> {
    private final boolean lookup;

    public static <R,T extends R> DeferredHolder<R,T> create(ResourceKey<? extends Registry<R>> registry, Identifier id) {
        return create(registry, ResourceKey.create(registry, id));
    }

    public static <R,T extends R> DeferredHolder<R,T> create(ResourceKey<? extends Registry<R>> registry, ResourceKey<R> key) {
        if (!key.isFor(registry)) throw new IllegalArgumentException("Foreign key " + key);
        return new DeferredHolder<>(key, true);
    }

    public static <R,T extends R> DeferredHolder<R,T> createCommon(ResourceKey<R> key) {
        return create(key.registryKey(), key);
    }
    private final String source = StackWalker.getInstance().walk(frames -> frames
            .filter(frame -> !frame.getClassName().startsWith("net.neoforged.neoforge.registries."))
            .findFirst().map(Object::toString).orElse("unknown"));

    public String declarationSource() { return source; }
    private volatile Holder.Reference<R> delegate;

    protected DeferredHolder(ResourceKey<R> key) { this(key, false); }
    protected DeferredHolder(ResourceKey<R> key, boolean lookup) {
        super(Type.STAND_ALONE, null, java.util.Objects.requireNonNull(key), null);
        this.lookup = lookup;
    }

    void bind(Registry<R> registry) {
        if (delegate != null) throw new IllegalStateException("Already bound " + key());
        delegate = registry.getOrThrow(key());
    }

    @Override public net.minecraft.core.HolderLookup.RegistryLookup<R> unwrapLookup() {
        return delegate != null ? delegate.unwrapLookup()
                : net.minecraft.core.HolderLookup.Provider.builtins().lookupRegistry(getRegistryKey()).orElse(null);
    }
    @Override public boolean canSerializeIn(net.minecraft.core.HolderOwner<R> owner) {
        return isBound() && delegate.canSerializeIn(owner);
    }
    @Override public boolean areComponentsBound() { return isBound() && delegate.areComponentsBound(); }
    @Override public net.minecraft.core.component.DataComponentMap components() {
        return isBound() ? delegate.components() : net.minecraft.core.component.DataComponentMap.EMPTY;
    }
    @Override public boolean is(Holder<R> holder) { return isBound() && delegate.is(holder); }
    public ResourceKey<Registry<R>> getRegistryKey() { return key().registryKey(); }
    public Identifier getId() { return key().identifier(); }
    public Optional<ResourceKey<R>> unwrapKey() { return Optional.of(key()); }
    public Kind kind() { return Kind.REFERENCE; }
    public boolean isBound() {
        if (lookup && delegate == null)
            net.minecraft.core.HolderLookup.Provider.builtins().lookupRegistry(key().registryKey())
                    .flatMap(registry -> registry.get(key())).ifPresent(holder -> delegate = holder);
        return delegate != null;
    }
    public Optional<T> asOptional() { return isBound() ? Optional.of(get()) : Optional.empty(); }
    public Holder<R> getDelegate() { return isBound() ? delegate : this; }
    public boolean is(TagKey<R> tag) { return isBound() && delegate.is(tag); }
    public Stream<TagKey<R>> tags() { return isBound() ? delegate.tags() : Stream.empty(); }
    public T get() { return value(); }

    @SuppressWarnings("unchecked")
    public T value() {
        org.moddedmite.fishloader.builtin.highway.game.registry.RegistrationDiagnostics.read(key(), isBound());
        if (!isBound()) throw new IllegalStateException("Unbound " + key() + ". Wait for registration before reading its value");
        return (T) delegate.value();
    }

    public String toString() { return "DeferredHolder[" + key() + "]"; }
}
