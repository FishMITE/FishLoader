package net.minecraft.core;

import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import net.neoforged.neoforge.registries.RegistrySnapshot;
import java.util.ArrayList;
import net.minecraft.core.component.DataComponentLookup;
import java.util.HashMap;
import com.mojang.serialization.Lifecycle;
import java.util.stream.Stream;
import net.minecraft.tags.TagLoader;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import com.google.common.collect.ImmutableMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Single-writer registry. Finish registration before sharing the frozen registry with readers. */
public class MappedRegistry<T> extends net.neoforged.neoforge.registries.BaseMappedRegistry<T> implements WritableRegistry<T> {
    private record Entry<T>(Holder.Reference<T> holder, int id) {}

    private final ResourceKey<? extends Registry<T>> key;
    private final Map<Identifier, T> byName = new LinkedHashMap<>();
    private final IdentityHashMap<T, Entry<T>> byValue = new IdentityHashMap<>();
    private final ArrayList<T> byId = new ArrayList<>();
    private DataComponentLookup<T> componentLookup;
    @Override public DataComponentLookup<T> componentLookup() {
        return Objects.requireNonNull(componentLookup, "Registry not frozen yet");
    }

    private boolean frozen;
    @Override public boolean isEmpty() { return byName.isEmpty(); }
    public boolean isFrozen() { return frozen; }
    private Identifier defaultKey;
    private IdentityHashMap<T, Holder.Reference<T>> intrusive;
    protected MappedRegistry(ResourceKey<? extends Registry<T>> key, Set<Identifier> selected,
            Identifier defaultKey, int maxId, boolean sync, boolean intrusive) {
        this(key, selected);
        this.defaultKey = defaultKey;
        this.maxId = maxId;
        this.sync = sync;
        if (intrusive) {
            if (!selected.isEmpty()) throw new IllegalArgumentException("Intrusive entries cannot be predeclared");
            this.intrusive = new IdentityHashMap<>();
        }
    }

    /** Native R196 tables use connection-local translations instead of replacing global game slots. */
    public final boolean usesSnapshot() { return sync; }
    public Identifier getDefaultKey() { return defaultKey; }
    public boolean containsValue(T value) { return byValue.containsKey(value); }
    public Map<Identifier,Identifier> aliases() {
        var order = order();
        return order == null ? Collections.unmodifiableMap(aliases) : order.snapshot.aliases();
    }

    public Identifier resolve(Identifier id) {
        if (byName.containsKey(id)) return id;
        var mappings = aliases();
        while (!byName.containsKey(id) && mappings.containsKey(id)) id = mappings.get(id);
        return id;
    }

    public ResourceKey<T> resolve(ResourceKey<T> name) {
        if (!name.isFor(key)) throw new IllegalArgumentException("Foreign key " + name);
        var id = resolve(name.identifier());
        return id == name.identifier() ? name : ResourceKey.create(key, id);
    }

    public Holder.Reference<T> createIntrusiveHolder(T value) {
        if (frozen || intrusive == null) throw new IllegalStateException("Cannot create intrusive holder in " + key);
        var bound = byValue.get(value);
        if (bound != null) return bound.holder();
        return intrusive.computeIfAbsent(Objects.requireNonNull(value), v -> Holder.Reference.createIntrusive(this, v));
    }
    private volatile DataMaps<?> dataMaps = new DataMaps<>();

    private final Map<ResourceKey<T>, Holder.Reference<T>> pending = new LinkedHashMap<>();

    Holder.Reference<T> reserve(ResourceKey<T> name) {
        if (!name.isFor(key)) throw new IllegalArgumentException("Foreign key " + name);
        return get(name.identifier()).orElseGet(() -> {
            if (intrusive != null) throw new IllegalStateException("This registry can't create new holders without value");
            validateWrite(name);
            return pending.computeIfAbsent(name,k -> Holder.Reference.createStandAlone(this,k));
        });
    }

    private final Map<TagKey<T>, HolderSet.Named<T>> frozenTags = new IdentityHashMap<>();
    private volatile TagSet<T> allTags = TagSet.unbound();
    private Lifecycle lifecycle = Lifecycle.stable();
    private final Map<ResourceKey<T>, RegistrationInfo> registration = new IdentityHashMap<>();

    public MappedRegistry(ResourceKey<? extends Registry<T>> key, Lifecycle lifecycle) {
        this(key, lifecycle, false);
    }

    public MappedRegistry(ResourceKey<? extends Registry<T>> key, Lifecycle lifecycle, boolean intrusive) {
        this(key, Set.of(), null, Integer.MAX_VALUE, false, intrusive);
        this.lifecycle = lifecycle;
    }

    @Override public Lifecycle registryLifecycle() { return lifecycle; }
    @Override public Optional<RegistrationInfo> registrationInfo(ResourceKey<T> key) {
        return Optional.ofNullable(registration.get(resolve(key)));
    }

    public MappedRegistry(ResourceKey<? extends Registry<T>> key) {
        this.key = Objects.requireNonNull(key);
    }

    /** Only datapack loading exposes pending keys to registry codecs. */
    private boolean loadingEntries;

    protected MappedRegistry(ResourceKey<? extends Registry<T>> key, Set<Identifier> selected) {
        this(key);
        for (var id : selected) {
            var name = ResourceKey.create(key, id);
            pending.put(name, Holder.Reference.createStandAlone(this, name));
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
        var batch = dataMaps.current.batch;
        return batch.sources.get(type) == this ? batch.get(type) : Map.of();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<DataMapType<T, ?>, Map<ResourceKey<T>, ?>> getDataMaps() {
        var batch = dataMaps.current.batch;
        var result = new IdentityHashMap<DataMapType<T, ?>, Map<ResourceKey<T>, ?>>();
        batch.sources.forEach((type, owner) -> {
            if (owner == this) result.put((DataMapType<T, ?>) type, (Map<ResourceKey<T>, ?>) batch.values.get(type));
        });
        return Collections.unmodifiableMap(result);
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
            for (var registry : registries) {
                registry.dataMaps = this;
            }
        }

        /** Attach a newly frozen table while building its first candidate snapshot. */
        public void attach(MappedRegistry<?> registry) {
            if (!managed || !staged.isBound() || !registry.frozen || registry.dataMaps.managed)
                throw new IllegalStateException("Cannot attach " + registry.key());
            registry.dataMaps = this;
        }

        /** Only the preparation call tree sees candidate numeric IDs. Other readers retain the committed view. */
        public <V, X extends Throwable> V prepareMaps(Batch candidate, ScopedValue.CallableOp<V, X> action) throws X {
            validate(candidate);
            return ScopedValue.where(staged, candidate).call(action);
        }

        public static final class Batch {
            private final Map<MappedRegistry<?>, Order<?>> orders = new IdentityHashMap<>();

            /** Validate the entire permutation before exposing a server's numeric IDs. */
            public <R> void order(MappedRegistry<R> owner, RegistrySnapshot snapshot) {
                var names = snapshot.names();
                if (!owner.sync || !owner.frozen || names.size() != owner.size())
                    throw new IllegalArgumentException("Invalid registry order for " + owner.key);
                var values = new ArrayList<R>();
                var ids = new IdentityHashMap<R,Integer>();
                for (var name : names) {
                    var value = owner.byName.get(name);
                    if (value == null || ids.put(value, values.size()) != null)
                        throw new IllegalArgumentException("Unknown or duplicate " + name + " in " + owner.key);
                    values.add(value);
                }
                orders.put(owner, new Order<>(List.copyOf(values), ids, snapshot));
                owners.add(owner);
            }

            private final Map<DataMapType<?, ?>, MappedRegistry<?>> sources = new IdentityHashMap<>();
            private final Map<DataMapType<?, ?>, Map<?, ?>> values = new IdentityHashMap<>();
            private final Set<MappedRegistry<?>> owners = Collections.newSetFromMap(new IdentityHashMap<>());

            public Batch copy() {
                var copy = new Batch();
                copy.orders.putAll(orders);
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
                var canonical = new LinkedHashMap<ResourceKey<R>, A>();
                data.forEach((target, value) -> {
                    var key = owner.resolve(target);
                    if (!owner.byName.containsKey(key.identifier())) throw new IllegalArgumentException("Unknown data map target " + key);
                    if (canonical.putIfAbsent(key, Objects.requireNonNull(value)) != null)
                        throw new IllegalArgumentException("Duplicate data map target " + key);
                });
                var copy = Map.copyOf(canonical);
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
            var previous = current;
            if (previous.batch.orders.isEmpty() && next.orders.isEmpty()) {
                current = new Published<>(next.copy(), state);
                return;
            }
            var changed = new LinkedHashSet<>(previous.batch.orders.keySet());
            changed.addAll(next.orders.keySet());
            changed.removeIf(r -> {
                var before = previous.batch.orders.get(r);
                var after = next.orders.get(r);
                return before != null && after != null && before.snapshot.equals(after.snapshot);
            });
            try {
                for (var registry : changed) registry.clearForSync();
                var prepared = new Published<>(next.copy(), state);
                ScopedValue.where(staged, prepared.batch).run(() -> changed.forEach(MappedRegistry::rebake));
                current = prepared;
            } catch (RuntimeException | Error failure) {
                current = previous;
                for (var registry : changed) {
                    try {
                        registry.clearForSync();
                        registry.rebake();
                    } catch (RuntimeException | Error restore) { failure.addSuppressed(restore); }
                }
                throw failure;
            }
        }
    }

    /** MITE registries override this to return the already validated game array slot. */
    protected int idForRegistration(T value) {
        return byId.size();
    }

    public void validateWrite(ResourceKey<T> name) {
        if (frozen) throw new IllegalStateException("Frozen registry " + key);
        if (name.identifier().getNamespace().isEmpty() || name.identifier().getPath().isEmpty()) {
            throw new IllegalArgumentException("Empty registry namespace or path in " + name);
        }
        if (!name.isFor(key)) throw new IllegalArgumentException(name + " does not belong to " + key);
        if (byName.containsKey(name.identifier())) throw new IllegalArgumentException("Duplicate key " + name);
    }

    @Override
    public Holder.Reference<T> register(ResourceKey<T> name, T value, RegistrationInfo info) {
        validateWrite(name);
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(info);
        var previous = byValue.get(value);
        if (previous != null) throw new IllegalArgumentException(name + " already registered as " + previous.holder().key());
        int id = idForRegistration(value);
        validateIdInRange(id);
        if (id < 0 || id < byId.size() && byId.get(id) != null) throw new IllegalArgumentException("Invalid or occupied slot " + id + " for " + name);

        if (intrusive != null && !intrusive.containsKey(value))
            throw new IllegalStateException("Missing intrusive holder for " + name);
        while (byId.size() <= id) byId.add(null);
        byId.set(id, value);
        var holder = pending.remove(name);
        if (intrusive != null) {
            holder = intrusive.remove(value);
            holder.bindKey(name);
        } else {
            if (holder == null) holder = Holder.Reference.createStandAlone(this, name);
            holder.bindValue(value);
        }
        byValue.put(value, new Entry<>(holder,id));
        byName.put(name.identifier(), value);
        registration.put(name, info);
        lifecycle = lifecycle.add(info.lifecycle());
        for (var callback : addCallbacks) callback.onAdd(this, id, name, value);
        return holder;
    }

    @Override
    public Optional<Holder.Reference<T>> get(ResourceKey<T> id) {
        if (!id.isFor(key)) return Optional.empty();
        var resolved = resolve(id);
        var reserved = pending.get(resolved);
        return reserved == null ? reference(byName.get(resolved.identifier())) : Optional.of(reserved);
    }

    private Optional<Holder.Reference<T>> reference(T value) {
        var entry = byValue.get(value);
        return entry == null ? Optional.empty() : Optional.of(entry.holder());
    }

    @Override
    public Optional<Holder.Reference<T>> get(Identifier id) {
        id = resolve(id);
        if (loadingEntries) {
            var ref = pending.get(ResourceKey.create(key, id));
            if (ref != null) return Optional.of(ref);
        }
        return reference(byName.get(id));
    }

    @Override
    public Optional<Holder.Reference<T>> get(int id) {
        return reference(exactById(id));
    }

    @Override
    public Holder<T> wrapAsHolder(T value) {
        var entry = byValue.get(value);
        return entry == null ? Holder.direct(value) : entry.holder();
    }

    protected void validateWrite() {
        if (frozen) throw new IllegalStateException("Frozen registry " + key);
    }

    private HolderSet.Named<T> createTag(TagKey<T> tag) {
        if (!tag.isFor(key)) throw new IllegalArgumentException("Foreign tag " + tag);
        return new HolderSet.Named<>(this, tag);
    }

    private HolderSet.Named<T> getOrCreateTagForRegistration(TagKey<T> tag) {
        validateWrite();
        return frozenTags.computeIfAbsent(tag, this::createTag);
    }

    private Holder.Reference<T> validateAndUnwrapTagElement(TagKey<T> tag, Holder<T> value) {
        if (!value.canSerializeIn(this)) throw new IllegalStateException("Foreign holder " + value + " in " + tag);
        if (value instanceof Holder.Reference<T> ref) return ref;
        throw new IllegalStateException("Direct holder " + value + " in " + tag);
    }

    public Stream<Holder.Reference<T>> listElements() {
        return java.util.stream.StreamSupport.stream(spliterator(), false).map(v -> byValue.get(v).holder());
    }

    @Override
    public Optional<HolderSet.Named<T>> get(TagKey<T> tag) { return allTags.get(tag); }

    @Override
    public Stream<HolderSet.Named<T>> getTags() { return allTags.getTags(); }

    public void bindTags(Map<TagKey<T>, List<Holder<T>>> pendingTags) {
        validateWrite();
        pendingTags.forEach((id, values) -> this.getOrCreateTagForRegistration((TagKey<T>)id).bind((List<Holder<T>>)values));
    }

    private void refreshTagsInHolders() {
        Map<Holder.Reference<T>, List<TagKey<T>>> tagsForElement = new IdentityHashMap<>();
        this.listElements().forEach(h -> tagsForElement.put(h, new ArrayList<>()));
        this.allTags.forEach((id, values) -> {
            for (Holder<T> value : values) {
                Holder.Reference<T> reference = this.validateAndUnwrapTagElement((TagKey<T>)id, value);
                tagsForElement.get(reference).add((TagKey<T>)id);
            }
        });
        tagsForElement.forEach(Holder.Reference::bindTags);
    }

    public void bindAllTagsToEmpty() {
        validateWrite();
        this.frozenTags.values().forEach(e -> e.bind(List.of()));
    }

    @Override
    public HolderGetter<T> createRegistrationLookup() {
        validateWrite();
        return new HolderGetter<T>() {
            @Override
            public Optional<Holder.Reference<T>> get(ResourceKey<T> id) {
                return Optional.of(this.getOrThrow(id));
            }

            @Override
            public Holder.Reference<T> getOrThrow(ResourceKey<T> id) {
                return reserve(resolve(id));
            }

            @Override
            public Optional<HolderSet.Named<T>> get(TagKey<T> id) {
                return Optional.of(this.getOrThrow(id));
            }

            @Override
            public HolderSet.Named<T> getOrThrow(TagKey<T> id) {
                return MappedRegistry.this.getOrCreateTagForRegistration(id);
            }

            @Override
            public boolean canSerialize(HolderOwner<T> owner) {
                return MappedRegistry.this.canSerialize(owner);
            }

            @Override
            public Optional<net.neoforged.neoforge.registries.holdersets.AnyHolderSet<T>> getCompleteHolderSet() {
                return MappedRegistry.this.getCompleteHolderSet();
            }
        };
    }

    @Override
    public Registry.PendingTags<T> prepareTagReload(TagLoader.LoadResult<T> tags) {
        if (!this.frozen) {
            throw new IllegalStateException("Invalid method used for tag loading");
        }

        ImmutableMap.Builder<TagKey<T>, HolderSet.Named<T>> pendingTagsBuilder = ImmutableMap.builder();
        final Map<TagKey<T>, List<Holder<T>>> pendingContents = new HashMap<>();
        tags.tags().forEach((id, contents) -> {
            HolderSet.Named<T> tagToAdd = this.frozenTags.get(id);
            if (tagToAdd == null) {
                tagToAdd = this.createTag((TagKey<T>)id);
            }

            pendingTagsBuilder.put((TagKey<T>)id, tagToAdd);
            pendingContents.put((TagKey<T>)id, List.copyOf(contents));
        });
        final var pendingTags = pendingTagsBuilder.build();
        final HolderLookup.RegistryLookup<T> patchedHolder = new HolderLookup.RegistryLookup.Delegate<T>() {
            @Override
            public HolderLookup.RegistryLookup<T> parent() {
                return MappedRegistry.this;
            }

            @Override
            public Optional<HolderSet.Named<T>> get(TagKey<T> id) {
                return Optional.ofNullable(pendingTags.get(id));
            }

            @Override
            public Stream<HolderSet.Named<T>> listTags() {
                return pendingTags.values().stream();
            }
        };
        return new Registry.PendingTags<T>() {
            @Override
            public ResourceKey<? extends Registry<? extends T>> key() {
                return MappedRegistry.this.key();
            }

            @Override
            public int size() {
                return pendingContents.size();
            }

            @Override
            public HolderLookup.RegistryLookup<T> lookup() {
                return patchedHolder;
            }

            // Neo: Make the underlying staged tag contents accessible for loading condition evaluation.
            @Override
            public Map<TagKey<T>, List<Holder<T>>> contents() {
                return Collections.unmodifiableMap(pendingContents);
            }

            @Override
            public void apply() {
                pendingTags.forEach((id, tag) -> {
                    List<Holder<T>> values = pendingContents.getOrDefault(id, List.of());
                    tag.bind(values);
                });
                MappedRegistry.this.allTags = TagSet.fromMap(pendingTags);
                MappedRegistry.this.refreshTagsInHolders();
            }
        };
    }

    @Override
    public T getValue(Identifier id) {
        return byName.getOrDefault(resolve(id), byName.get(defaultKey));
    }

    @Override
    public Identifier getKey(T value) {
        var entry = byValue.get(value);
        return entry == null ? defaultKey : entry.holder().key().identifier();
    }

    @Override
    public Optional<ResourceKey<T>> getResourceKey(T value) {
        var entry = byValue.get(value);
        return entry == null ? Optional.empty() : Optional.of(entry.holder().key());
    }

    @Override
    public int getId(T value) {
        var entry = byValue.get(value);
        if (entry == null && defaultKey != null) entry = byValue.get(byName.get(defaultKey));
        if (entry == null) return DEFAULT;
        var order = order();
        return order == null ? entry.id() : order.ids.get(entry.holder().value());
    }

    @Override
    public T byId(int id) {
        var value = exactById(id);
        return value == null ? byName.get(defaultKey) : value;
    }

    private T exactById(int id) {
        var order = order();
        var values = order == null ? byId : order.values;
        return id < 0 || id >= values.size() ? null : values.get(id);
    }

    private record Order<T>(List<T> values, IdentityHashMap<T,Integer> ids, RegistrySnapshot snapshot) {}

    @SuppressWarnings("unchecked")
    private Order<T> order() {
        return sync ? (Order<T>) dataMaps.view().orders.get(this) : null;
    }

    @Override
    protected void unfreeze(boolean clearTags) {
        if (clearTags) allTags = TagSet.unbound();
        frozen = false;
    }

    @Override
    protected void clear() {
        validateWrite();
        super.clear();
        byId.clear();
        byValue.replaceAll((value, entry) -> new Entry<>(entry.holder(), DEFAULT));
    }

    @Override
    protected void registerIdMapping(ResourceKey<T> name, int id) {
        validateWrite();
        validateIdInRange(id);
        if (id < 0 || id < byId.size() && byId.get(id) != null)
            throw new IllegalStateException("Invalid or duplicate id " + id + " for " + name);
        var holder = getOrThrow(name);
        while (byId.size() <= id) byId.add(null);
        byId.set(id, holder.value());
        byValue.put(holder.value(), new Entry<>(holder, id));
    }

    private void clearForSync() { clearCallbacks.forEach(callback -> callback.onClear(this)); }

    private void rebake() {
        for (var value : this) {
            var entry = byValue.get(value);
            for (var callback : addCallbacks) callback.onAdd(this, getId(value), entry.holder.key(), value);
        }
        bakeCallbacks.forEach(callback -> callback.onBake(this));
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
        var order = order();
        if (order != null) return order.values.iterator();
        return byId.stream().filter(Objects::nonNull).iterator();
    }

    @Override
    public Registry<T> freeze() {
        if (frozen) return this;
        if (defaultKey != null && !byName.containsKey(defaultKey)) throw new IllegalStateException("Missing default " + defaultKey);
        frozen = true;
        if (!pending.isEmpty()) throw new IllegalStateException("Unbound values in registry " + key + ": "
                + pending.keySet().stream().map(ResourceKey::identifier).sorted().toList());
        if (intrusive != null && !intrusive.isEmpty()) throw new IllegalStateException("Unregistered intrusive holders in " + key);
        bakeCallbacks.forEach(callback -> callback.onBake(this));
        if (allTags.isBound()) return this;
        var missing = frozenTags.values().stream().filter(t -> !t.isBound()).map(t -> t.key().location()).sorted().toList();
        if (!missing.isEmpty()) throw new IllegalStateException("Unbound tags in registry " + key + ": " + missing);
        componentLookup = new DataComponentLookup<>(holders());
        allTags = TagSet.fromMap(frozenTags);
        refreshTagsInHolders();
        loadingEntries = false;
        return this;
    }

    private interface TagSet<T> {
        static <T> MappedRegistry.TagSet<T> unbound() {
            return new MappedRegistry.TagSet<T>() {
                @Override
                public boolean isBound() {
                    return false;
                }

                @Override
                public Optional<HolderSet.Named<T>> get(TagKey<T> id) {
                    throw new IllegalStateException("Tags not bound, trying to access " + id);
                }

                @Override
                public void forEach(BiConsumer<? super TagKey<T>, ? super HolderSet.Named<T>> action) {
                    throw new IllegalStateException("Tags not bound");
                }

                @Override
                public Stream<HolderSet.Named<T>> getTags() {
                    throw new IllegalStateException("Tags not bound");
                }
            };
        }

        static <T> MappedRegistry.TagSet<T> fromMap(Map<TagKey<T>, HolderSet.Named<T>> tags) {
            return new MappedRegistry.TagSet<T>() {
                @Override
                public boolean isBound() {
                    return true;
                }

                @Override
                public Optional<HolderSet.Named<T>> get(TagKey<T> id) {
                    return Optional.ofNullable(tags.get(id));
                }

                @Override
                public void forEach(BiConsumer<? super TagKey<T>, ? super HolderSet.Named<T>> action) {
                    tags.forEach(action);
                }

                @Override
                public Stream<HolderSet.Named<T>> getTags() {
                    return tags.values().stream();
                }
            };
        }

        boolean isBound();

        Optional<HolderSet.Named<T>> get(TagKey<T> id);

        void forEach(BiConsumer<? super TagKey<T>, ? super HolderSet.Named<T>> action);

        Stream<HolderSet.Named<T>> getTags();
    }
}
