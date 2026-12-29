package net.minecraft.core;

import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.IWithData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/** Registration creates bound references only. Direct values never acquire a registry identity. */
public sealed interface Holder<T> extends IWithData<T> {
    enum Kind { DIRECT, REFERENCE }

    /** Late references must expose the canonical registry holder for identity checks. */
    non-sealed interface Delegating<T> extends Holder<T> {
        @Override Holder<T> getDelegate();

        @Override
        default <A> A getData(DataMapType<T, A> type) {
            var delegate = getDelegate();
            return delegate == this ? null : delegate.getData(type);
        }
    }

    default Holder<T> getDelegate() { return this; }

    T value();
    Kind kind();
    Optional<ResourceKey<T>> unwrapKey();
    boolean is(TagKey<T> tag);
    Stream<TagKey<T>> tags();

    default boolean isBound() { return true; }
    default boolean is(Identifier id) { return unwrapKey().map(key -> key.identifier().equals(id)).orElse(false); }
    default boolean is(ResourceKey<T> key) { return unwrapKey().filter(key::equals).isPresent(); }

    static <T> Direct<T> direct(T value) { return new Direct<>(value); }

    record Direct<T>(T value) implements Holder<T> {
        public Direct { Objects.requireNonNull(value); }
        public Kind kind() { return Kind.DIRECT; }
        public Optional<ResourceKey<T>> unwrapKey() { return Optional.empty(); }
        public boolean is(TagKey<T> tag) { return false; }
        public Stream<TagKey<T>> tags() { return Stream.empty(); }
    }

    final class Reference<T> implements Holder<T> {
        private final MappedRegistry<T> owner;
        private volatile ResourceKey<T> key;
        void bindKey(ResourceKey<T> key) {
            if (this.key != null) throw new IllegalStateException("Already keyed");
            this.key = Objects.requireNonNull(key);
        }
        private volatile T value;
        void bind(T value) {
            if (isBound()) throw new IllegalStateException("Already bound " + key);
            this.value = Objects.requireNonNull(value);
        }
        public boolean isBound() { return value != null && key != null; }

        Reference(MappedRegistry<T> owner, ResourceKey<T> key, T value) {
            this.owner = owner;
            this.key = key;
            this.value = value;
        }

        @Override
        public <A> A getData(DataMapType<T, A> type) {
            return isBound() ? owner.getDataMap(type).get(key) : null;
        }

        public ResourceKey<T> key() { return Objects.requireNonNull(key, "Unregistered intrusive holder"); }
        public T value() {
            if (value == null) throw new IllegalStateException("Unbound " + key);
            return value;
        }
        public Kind kind() { return Kind.REFERENCE; }
        public Optional<ResourceKey<T>> unwrapKey() { return Optional.ofNullable(key); }
        public boolean is(TagKey<T> tag) { return owner.tagsOf(this).contains(tag); }
        public Stream<TagKey<T>> tags() { return owner.tagsOf(this).stream(); }
        boolean belongsTo(MappedRegistry<T> registry) { return owner == registry; }
    }
}
