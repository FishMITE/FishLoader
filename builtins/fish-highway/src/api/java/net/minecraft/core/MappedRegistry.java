package net.minecraft.core;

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
    private final Map<ResourceKey<T>, Holder.Reference<T>> pending = new LinkedHashMap<>();

    Holder.Reference<T> reserve(ResourceKey<T> name) {
        if (!name.isFor(key)) throw new IllegalArgumentException("Foreign key " + name);
        return getHolder(name.identifier()).orElseGet(() -> {
            validateWrite(name);
            return pending.computeIfAbsent(name,k -> new Holder.Reference<>(this,k,null));
        });
    }

    private record Tags<T>(Map<TagKey<T>, HolderSet.Named<T>> sets,
                           Map<Holder.Reference<T>, Set<TagKey<T>>> reverse) {}
    private volatile Tags<T> tags;

    public MappedRegistry(ResourceKey<? extends Registry<T>> key) {
        this.key = Objects.requireNonNull(key);
    }

    @Override
    public ResourceKey<? extends Registry<T>> key() {
        return key;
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
        tags = new Tags<>(Collections.unmodifiableMap(sets), Collections.unmodifiableMap(reverse));
    }

    private Tags<T> requireTags() {
        var snapshot = tags;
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
        frozen = true;
        return this;
    }
}
