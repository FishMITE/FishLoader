package net.minecraft.core;

import com.mojang.datafixers.util.Either;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.Spliterator;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;


import net.neoforged.neoforge.common.extensions.IHolderSetExtension;

public interface HolderSet<T> extends Iterable<Holder<T>>, IHolderSetExtension<T> {
    Stream<Holder<T>> stream();

    int size();

    boolean isBound();

    Either<TagKey<T>, List<Holder<T>>> unwrap();

    Optional<Holder<T>> getRandomElement(RandomSource random);

    Holder<T> get(int index);

    boolean contains(final Holder<T> value);

    boolean canSerializeIn(HolderOwner<T> owner);

    Optional<TagKey<T>> unwrapKey();

    @Deprecated
    static <T> HolderSet.Named<T> emptyNamed(HolderOwner<T> owner, TagKey<T> key) {
        return new HolderSet.Named<T>(owner, key) {
            @Override
            public List<Holder<T>> contents() {
                throw new UnsupportedOperationException("Tag " + this.key() + " can't be dereferenced during construction");
            }
        };
    }

    static <T> HolderSet<T> empty() {
        return (HolderSet<T>)HolderSet.Direct.EMPTY;
    }

    @SafeVarargs
    static <T> HolderSet.Direct<T> direct(Holder<T>... values) {
        return new HolderSet.Direct<>(List.of(values));
    }

    static <T> HolderSet.Direct<T> direct(List<? extends Holder<T>> values) {
        return new HolderSet.Direct<>(List.copyOf(values));
    }

    @SafeVarargs
    static <E, T> HolderSet.Direct<T> direct(Function<E, Holder<T>> holderGetter, E... elements) {
        return direct(Stream.of(elements).map(holderGetter).toList());
    }

    static <E, T> HolderSet.Direct<T> direct(Function<E, Holder<T>> holderGetter, Collection<E> elements) {
        return direct(elements.stream().map(holderGetter).toList());
    }

    final class Direct<T> extends HolderSet.ListBacked<T> {
        private static final HolderSet.Direct<?> EMPTY = new HolderSet.Direct(List.of());
        private final List<Holder<T>> contents;
        private Set<Holder<T>> contentsSet;

        private Direct(List<Holder<T>> contents) {
            this.contents = contents;
        }

        @Override
        protected List<Holder<T>> contents() {
            return this.contents;
        }

        @Override
        public boolean isBound() {
            return true;
        }

        @Override
        public Either<TagKey<T>, List<Holder<T>>> unwrap() {
            return Either.right(this.contents);
        }

        @Override
        public Optional<TagKey<T>> unwrapKey() {
            return Optional.empty();
        }

        @Override
        public boolean contains(Holder<T> value) {
            if (this.contentsSet == null) {
                this.contentsSet = Set.copyOf(this.contents);
            }

            return this.contentsSet.contains(value);
        }

        @Override
        public String toString() {
            return "DirectSet[" + this.contents + "]";
        }

        @Override
        public boolean equals(Object obj) {
            return this == obj ? true : obj instanceof HolderSet.Direct<?> direct && this.contents.equals(direct.contents);
        }

        @Override
        public int hashCode() {
            return this.contents.hashCode();
        }
    }

    abstract class ListBacked<T> implements HolderSet<T> {
        protected abstract List<Holder<T>> contents();

        @Override
        public int size() {
            return this.contents().size();
        }

        @Override
        public Spliterator<Holder<T>> spliterator() {
            return this.contents().spliterator();
        }

        @Override
        public Iterator<Holder<T>> iterator() {
            return this.contents().iterator();
        }

        @Override
        public Stream<Holder<T>> stream() {
            return this.contents().stream();
        }

        @Override
        public Optional<Holder<T>> getRandomElement(RandomSource random) {
            return size() == 0 ? Optional.empty() : Optional.of(get(random.nextInt(size())));
        }

        @Override
        public Holder<T> get(int index) {
            return this.contents().get(index);
        }

        @Override
        public boolean canSerializeIn(HolderOwner<T> owner) {
            return true;
        }
    }

    class Named<T> extends HolderSet.ListBacked<T> {
        // Preparation may iterate tags before commit. Keep the published holders untouched on failure.
        private static final ScopedValue<java.util.Map<Named<?>, List<?>>> PENDING = ScopedValue.newInstance();

        public static <V, X extends Throwable> V withPendingTags(List<Registry.PendingTags<?>> updates,
                ScopedValue.CallableOp<V, X> action) throws X {
            var contents = new java.util.IdentityHashMap<Named<?>, List<?>>();
            for (var update : updates) collect(update, contents);
            return ScopedValue.where(PENDING, contents).call(action);
        }

        private static <E> void collect(Registry.PendingTags<E> update, java.util.Map<Named<?>, List<?>> result) {
            update.contents().forEach((key, values) -> result.put(update.lookup().getOrThrow(key), values));
        }

        @SuppressWarnings("unchecked")
        private List<Holder<T>> staged() {
            return PENDING.isBound() ? (List<Holder<T>>)PENDING.get().get(this) : null;
        }

        private final HolderOwner<T> owner;
        private final TagKey<T> key;
        private List<Holder<T>> contents;
        /// Neo: holds invalidation callbacks to be run when tags rebind
        private final List<Runnable> invalidationCallbacks = new java.util.ArrayList<>();

        protected Named(HolderOwner<T> owner, TagKey<T> key) {
            this.owner = owner;
            this.key = key;
        }

        void bind(List<Holder<T>> contents) {
            this.contents = List.copyOf(contents);
            // Neo: invoke invalidation listeners when tags rebind
            for (Runnable runnable : this.invalidationCallbacks) {
                runnable.run();
            }
        }

        public TagKey<T> key() {
            return this.key;
        }

        @Override
        public List<Holder<T>> contents() {
            var staged = staged();
            if (staged != null) return staged;
            if (this.contents == null) {
                throw new IllegalStateException("Trying to access unbound tag '" + this.key + "' from registry " + this.owner);
            } else {
                return this.contents;
            }
        }

        @Override
        public boolean isBound() {
            return this.contents != null || staged() != null;
        }

        @Override
        public Either<TagKey<T>, List<Holder<T>>> unwrap() {
            return Either.left(this.key);
        }

        @Override
        public Optional<TagKey<T>> unwrapKey() {
            return Optional.of(this.key);
        }

        @Override
        public boolean contains(Holder<T> value) {
            var staged = staged();
            return staged != null ? staged.contains(value) : value.is(this.key);
        }

        @Override
        public String toString() {
            return "NamedSet(" + this.key + ")[" + this.contents + "]";
        }

        @Override
        public boolean canSerializeIn(HolderOwner<T> context) {
            return context.canSerialize(this.owner);
        }

        /// Neo: add an invalidation listener to be notified when the bound tag contents change
        @Override
        public void addInvalidationListener(Runnable runnable) {
            this.invalidationCallbacks.add(runnable);
        }

        /// Neo: {@return whether this holderset can be immediately resolved to the contents it contains}
        @Override
        public boolean isImmediatelyResolvable() {
            return false;
        }
    }
}
