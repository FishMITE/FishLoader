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
public class DeferredHolder<R, T extends R> implements Holder.Delegating<R>, Supplier<T> {
    private final ResourceKey<R> key;
    private final String source = StackWalker.getInstance().walk(frames -> frames
            .filter(frame -> !frame.getClassName().startsWith("net.neoforged.neoforge.registries."))
            .findFirst().map(Object::toString).orElse("unknown"));

    public String declarationSource() { return source; }
    private volatile Holder.Reference<R> delegate;

    protected DeferredHolder(ResourceKey<R> key) { this.key = key; }

    void bind(Registry<R> registry) {
        if (delegate != null) throw new IllegalStateException("Already bound " + key);
        delegate = registry.getHolderOrThrow(key);
    }

    public ResourceKey<R> key() { return key; }
    public ResourceKey<Registry<R>> getRegistryKey() { return key.registryKey(); }
    public Identifier getId() { return key.identifier(); }
    public Optional<ResourceKey<R>> unwrapKey() { return Optional.of(key); }
    public Kind kind() { return Kind.REFERENCE; }
    public boolean isBound() { return delegate != null; }
    public Optional<T> asOptional() { return isBound() ? Optional.of(get()) : Optional.empty(); }
    public Holder<R> getDelegate() { return isBound() ? delegate : this; }
    public boolean is(TagKey<R> tag) { return isBound() && delegate.is(tag); }
    public Stream<TagKey<R>> tags() { return isBound() ? delegate.tags() : Stream.empty(); }
    public T get() { return value(); }

    @SuppressWarnings("unchecked")
    public T value() {
        org.moddedmite.fishloader.builtin.highway.game.registry.RegistrationDiagnostics.read(key, isBound());
        if (!isBound()) throw new IllegalStateException("Unbound " + key + ". Wait for registration before reading its value");
        return (T) delegate.value();
    }

    public String toString() { return "DeferredHolder[" + key + "]"; }
}
