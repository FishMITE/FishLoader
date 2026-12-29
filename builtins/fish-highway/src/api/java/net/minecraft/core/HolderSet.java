package net.minecraft.core;

import net.minecraft.tags.TagKey;

import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public interface HolderSet<T> extends Iterable<Holder<T>> {
    List<Holder<T>> contents();
    Optional<TagKey<T>> unwrapKey();

    default int size() { return contents().size(); }
    default Holder<T> get(int index) { return contents().get(index); }
    default Iterator<Holder<T>> iterator() { return contents().iterator(); }
    default Stream<Holder<T>> stream() { return contents().stream(); }
    default boolean contains(Holder<T> holder) { return contents().stream().anyMatch(entry -> entry.getDelegate().equals(holder.getDelegate())); }

    static <T> Direct<T> direct(List<? extends Holder<T>> values) {
        return new Direct<>(List.copyOf(values));
    }

    @SafeVarargs
    static <T> Direct<T> direct(Holder<T>... values) {
        return new Direct<>(List.of(values));
    }

    record Direct<T>(List<Holder<T>> contents) implements HolderSet<T> {
        public Direct { contents = List.copyOf(contents); }
        public Optional<TagKey<T>> unwrapKey() { return Optional.empty(); }
    }

    final class Named<T> implements HolderSet<T> {
        private final MappedRegistry<T> owner;
        private final TagKey<T> key;
        private final List<Holder<T>> contents;

        Named(MappedRegistry<T> owner, TagKey<T> key, List<Holder<T>> contents) {
            this.owner = owner;
            this.key = key;
            this.contents = List.copyOf(contents);
        }

        public boolean belongsTo(Registry<T> registry) { return owner == registry; }
        public TagKey<T> key() { return key; }
        List<Holder<T>> initialContents() { return contents; }

        /** A retained named handle follows replacement and becomes empty on removal. */
        public List<Holder<T>> contents() {
            var current = owner.getTag(key).orElse(null);
            return current == null ? List.of() : current.contents;
        }
        public Optional<TagKey<T>> unwrapKey() { return Optional.of(key); }
        public boolean contains(Holder<T> holder) {
            return holder.getDelegate() instanceof Holder.Reference<T> ref && ref.belongsTo(owner) && ref.is(key);
        }
    }
}
