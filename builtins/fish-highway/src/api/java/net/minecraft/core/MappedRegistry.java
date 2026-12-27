package net.minecraft.core;

import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Single-writer registry. Finish registration before sharing the frozen registry with readers. */
public class MappedRegistry<T> implements WritableRegistry<T> {
    private record Entry<T>(Holder.Reference<T> holder, int id) {}

    private final ResourceKey<? extends Registry<T>> key;
    private final Map<Identifier, T> byName = new LinkedHashMap<>();
    private final IdentityHashMap<T, Entry<T>> byValue = new IdentityHashMap<>();
    private final ArrayList<T> byId = new ArrayList<>();
    private boolean frozen;
    private volatile DataMaps<?> dataMaps = new DataMaps<>();

    private final Map<ResourceKey<T>, Holder.Reference<T>> pending = new LinkedHashMap<>();

    Holder.Reference<T> reserve(ResourceKey<T> name) {
        if (!name.isFor(key)) throw new IllegalArgumentException("Foreign key " + name);
        return getHolder(name.identifier()).orElseGet(() -> {
            validateWrite(name);
            return pending.computeIfAbsent(name,k -> new Holder.Reference<>(this,k,null));
        });
    }

    private record Tags<T>(Map<TagKey<T>, HolderSet.Named<T>> sets,
                           Map<Holder.Reference<T>, Set<TagKey<T>>> reverse) {
        boolean sameMembers(Tags<?> other) {
            return sets.keySet().equals(other.sets.keySet()) && sets.entrySet().stream().allMatch(entry ->
                    entry.getValue().initialContents().equals(other.sets.get(entry.getKey()).initialContents()));
        }
    }
    private volatile Tags<T> tags;

    public MappedRegistry(ResourceKey<? extends Registry<T>> key) {
        this.key = Objects.requireNonNull(key);
    }

    /** Only datapack loading exposes pending keys to registry codecs. */
    private boolean loadingEntries;

    protected MappedRegistry(ResourceKey<? extends Registry<T>> key, Set<Identifier> selected) {
        this(key);
        for (var id : selected) {
            var name = ResourceKey.create(key, id);
            pending.put(name, new Holder.Reference<>(this, name, null));
        }
        loadingEntries = !selected.isEmpty();
    }

    @Override
    public ResourceKey<? extends Registry<T>> key() {
        return key;
    }

    @Override
    @SuppressWarnings("unchecked")
    public final <A> Map<ResourceKey<T>, A> getDataMap(DataMapType<T, A> type) {
        if (!key.equals(type.registryKey())) throw new IllegalArgumentException("Foreign data map " + type.id());
        var batch = dataMaps.view();
        return batch.sources.get(type) == this ? batch.get(type) : Map.of();
    }

    /** Single-writer binding for standalone registry implementations. */
    protected final <A> void bindDataMap(DataMapType<T, A> type, Map<ResourceKey<T>, A> values) {
        if (dataMaps.managed) throw new IllegalStateException("Managed registry " + key);
        var next = new DataMaps.Batch();
        next.values.putAll(dataMaps.current.batch.values);
        next.sources.putAll(dataMaps.current.batch.sources);
        next.put(this, type, values);
        dataMaps.publish(next);
    }

    /** One publication point for an entire set of frozen registries. */
    public static final class DataMaps<S> {
        private record Published<S>(Batch batch, S state) {}
        private volatile Published<S> current = new Published<>(new Batch(), null);

        /** Runtime metadata and registry contents are committed by a single volatile write. */
        public S state() { return current.state; }
        private Batch view() { return staged.orElse(current.batch); }

        private final ScopedValue<Batch> staged = ScopedValue.newInstance();
        private final boolean managed;

        private DataMaps() { managed = false; }

        public DataMaps(Collection<? extends MappedRegistry<?>> registries) {
            managed = true;
            var keys = new LinkedHashSet<ResourceKey<?>>();
            for (var registry : registries) {
                if (!registry.frozen || registry.dataMaps.managed || !keys.add(registry.key()))
                    throw new IllegalStateException("Cannot attach data maps to " + registry.key());
            }
            for (var registry : registries) registry.dataMaps = this;
        }

        /** Attach a newly frozen table while building its first candidate snapshot. */
        public void attach(MappedRegistry<?> registry) {
            if (!managed || !staged.isBound() || !registry.frozen || registry.dataMaps.managed)
                throw new IllegalStateException("Cannot attach " + registry.key());
            registry.dataMaps = this;
        }

        /** Only the preparation call tree sees candidate tags and maps. Other readers retain the committed view. */
        public <V, X extends Throwable> V withTags(Batch candidate, ScopedValue.CallableOp<V, X> action) throws X {
            validate(candidate);
            return ScopedValue.where(staged, candidate).call(action);
        }

        public static final class Batch {
            private final Map<MappedRegistry<?>, Tags<?>> tags = new IdentityHashMap<>();

            public <R> void tags(MappedRegistry<R> owner, Map<TagKey<R>, List<Holder.Reference<R>>> definitions) {
                if (owner.tags == null) throw new IllegalStateException("Tags not initialized for " + owner.key());
                tags.put(owner, owner.buildTags(definitions));
                owners.add(owner);
            }

            public boolean hasTagChanges() {
                return tags.entrySet().stream().anyMatch(e -> !e.getKey().tags.sameMembers(e.getValue()));
            }

            public boolean hasTagChanges(Collection<? extends MappedRegistry<?>> registries) {
                for (MappedRegistry<?> r : registries)
                    if (tags.containsKey(r) && !r.tags.sameMembers(tags.get(r))) return true;
                return false;
            }

            public Batch tagsOnly() {
                var copy = new Batch();
                copy.tags.putAll(tags);
                copy.owners.addAll(tags.keySet());
                return copy;
            }

            private final Map<DataMapType<?, ?>, MappedRegistry<?>> sources = new IdentityHashMap<>();
            private final Map<DataMapType<?, ?>, Map<?, ?>> values = new IdentityHashMap<>();
            private final Set<MappedRegistry<?>> owners = Collections.newSetFromMap(new IdentityHashMap<>());

            public Batch copy() {
                var copy = tagsOnly();
                copy.values.putAll(values);
                copy.sources.putAll(sources);
                copy.owners.addAll(owners);
                return copy;
            }

            @SuppressWarnings("unchecked")
            public <R,A> Map<ResourceKey<R>, A> get(DataMapType<R,A> type) {
                return (Map<ResourceKey<R>, A>) values.getOrDefault(type, Map.of());
            }

            public <R, A> void put(MappedRegistry<R> owner, DataMapType<R, A> type, Map<ResourceKey<R>, A> data) {
                if (!owner.frozen) throw new IllegalStateException("Data maps require frozen registry " + owner.key());
                if (!owner.key().equals(type.registryKey())) throw new IllegalArgumentException("Foreign data map " + type.id());
                var copy = Map.copyOf(data);
                for (var target : copy.keySet()) {
                    if (!owner.containsKey(target)) throw new IllegalArgumentException("Unknown data map target " + target);
                }
                owners.add(owner);
                var prior = sources.putIfAbsent(type, owner);
                if (prior != null && prior != owner) throw new IllegalArgumentException("Foreign registry instance " + owner.key());
                values.put(type, copy);
            }
        }

        private void validate(Batch next) {
            for (var owner : next.owners) {
                if (owner.dataMaps != this) throw new IllegalArgumentException("Foreign registry " + owner.key());
            }
        }

        public void publish(Batch next) { publish(next, current.state); }

        public void publish(Batch next, S state) {
            validate(next);
            current = new Published<>(next.copy(), state);
        }
    }

    /** One-time startup binding for custom registries created by mods. */
    public final void bindStartupTags(Map<TagKey<T>, List<Holder.Reference<T>>> definitions) {
        bindTags(definitions);
    }

    /** MITE registries override this to return the already validated game array slot. */
    protected int idForRegistration(T value) {
        return byId.size();
    }

    @Override
    public void validateWrite(ResourceKey<T> name) {
        if (frozen) throw new IllegalStateException("Frozen registry " + key);
        if (name.identifier().getNamespace().isEmpty() || name.identifier().getPath().isEmpty()) {
            throw new IllegalArgumentException("Empty registry namespace or path in " + name);
        }
        if (!name.isFor(key)) throw new IllegalArgumentException(name + " does not belong to " + key);
        if (byName.containsKey(name.identifier())) throw new IllegalArgumentException("Duplicate key " + name);
    }

    @Override
    public void register(ResourceKey<T> name, T value) {
        validateWrite(name);
        Objects.requireNonNull(value, "value");
        var previous = byValue.get(value);
        if (previous != null) throw new IllegalArgumentException(name + " already registered as " + previous.holder().key());
        int id = idForRegistration(value);
        if (id < 0 || byId(id) != null) throw new IllegalArgumentException("Invalid or occupied slot " + id + " for " + name);

        while (byId.size() <= id) byId.add(null);
        byId.set(id, value);
        var holder = pending.remove(name);
        if (holder == null) holder = new Holder.Reference<>(this,name,value);
        else holder.bind(value);
        byValue.put(value, new Entry<>(holder,id));
        byName.put(name.identifier(), value);
    }

    private Optional<Holder.Reference<T>> reference(T value) {
        var entry = byValue.get(value);
        return entry == null ? Optional.empty() : Optional.of(entry.holder());
    }

    @Override
    public Optional<Holder.Reference<T>> getHolder(Identifier id) {
        if (loadingEntries) {
            var ref = pending.get(ResourceKey.create(key, id));
            if (ref != null) return Optional.of(ref);
        }
        return reference(getValue(id));
    }

    @Override
    public Optional<Holder.Reference<T>> getHolder(int id) {
        return reference(byId(id));
    }

    @Override
    public Holder<T> wrapAsHolder(T value) {
        var entry = byValue.get(value);
        return entry == null ? Holder.direct(value) : entry.holder();
    }

    /** Single writer. Only publish after validating all memberships in both directions. */
    protected final void bindTags(Map<TagKey<T>, ? extends Collection<Holder.Reference<T>>> definitions) {
        if (!frozen || tags != null) throw new IllegalStateException("Cannot bind tags for " + key);
        tags = buildTags(definitions);
    }

    private Tags<T> buildTags(Map<TagKey<T>, ? extends Collection<Holder.Reference<T>>> definitions) {
        var sets = new LinkedHashMap<TagKey<T>, HolderSet.Named<T>>();
        var reverse = new IdentityHashMap<Holder.Reference<T>, Set<TagKey<T>>>();
        definitions.forEach((tag, members) -> {
            if (!tag.isFor(key)) throw new IllegalArgumentException("Wrong registry for " + tag);
            var unique = new LinkedHashSet<>(members);
            for (var ref : unique) {
                if (!ref.belongsTo(this)) throw new IllegalArgumentException("Foreign holder " + ref.key() + " in " + tag);
                reverse.computeIfAbsent(ref, ignored -> new LinkedHashSet<>()).add(tag);
            }
            sets.put(tag, new HolderSet.Named<>(this, tag, List.copyOf(unique)));
        });
        reverse.replaceAll((ref, keys) -> Collections.unmodifiableSet(keys));
        return new Tags<>(Collections.unmodifiableMap(sets), Collections.unmodifiableMap(reverse));
    }

    @SuppressWarnings("unchecked")
    private Tags<T> requireTags() {
        var view = dataMaps.view();
        var snapshot = (Tags<T>) view.tags.getOrDefault(this, tags);
        if (snapshot == null) throw new IllegalStateException("Tags not bound for " + key);
        return snapshot;
    }

    final Set<TagKey<T>> tagsOf(Holder.Reference<T> ref) {
        return requireTags().reverse().getOrDefault(ref, Set.of());
    }

    @Override
    public Optional<HolderSet.Named<T>> getTag(TagKey<T> tag) {
        return Optional.ofNullable(requireTags().sets().get(tag));
    }

    @Override
    public Set<TagKey<T>> getTagNames() {
        return requireTags().sets().keySet();
    }

    @Override
    public T getValue(Identifier id) {
        return byName.get(id);
    }

    @Override
    public Identifier getKey(T value) {
        var entry = byValue.get(value);
        return entry == null ? null : entry.holder().key().identifier();
    }

    @Override
    public Optional<ResourceKey<T>> getResourceKey(T value) {
        var entry = byValue.get(value);
        return entry == null ? Optional.empty() : Optional.of(entry.holder().key());
    }

    @Override
    public int getId(T value) {
        var entry = byValue.get(value);
        return entry == null ? DEFAULT : entry.id();
    }

    @Override
    public T byId(int id) {
        return id < 0 || id >= byId.size() ? null : byId.get(id);
    }

    @Override
    public int size() {
        return byName.size();
    }

    @Override
    public Set<Identifier> keySet() {
        return Collections.unmodifiableSet(byName.keySet());
    }

    @Override
    public Iterator<T> iterator() {
        return byId.stream().filter(Objects::nonNull).iterator();
    }

    @Override
    public Registry<T> freeze() {
        if (!pending.isEmpty()) throw new IllegalStateException("Missing entries " + pending.keySet());
        loadingEntries = false;
        frozen = true;
        return this;
    }
}
