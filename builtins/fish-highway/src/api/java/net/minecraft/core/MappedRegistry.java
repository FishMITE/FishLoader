package net.minecraft.core;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Single-writer registry. Finish registration before sharing the frozen registry with readers. */
public class MappedRegistry<T> implements WritableRegistry<T> {
    private record Entry<T>(ResourceKey<T> key, int id) {}

    private final ResourceKey<? extends Registry<T>> key;
    private final Map<Identifier, T> byName = new LinkedHashMap<>();
    private final IdentityHashMap<T, Entry<T>> byValue = new IdentityHashMap<>();
    private final ArrayList<T> byId = new ArrayList<>();
    private boolean frozen;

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
        if (previous != null) throw new IllegalArgumentException(name + " already registered as " + previous.key());
        int id = idForRegistration(value);
        if (id < 0 || byId(id) != null) throw new IllegalArgumentException("Invalid or occupied slot " + id + " for " + name);

        while (byId.size() <= id) byId.add(null);
        byId.set(id, value);
        byValue.put(value, new Entry<>(name, id));
        byName.put(name.identifier(), value);
    }

    @Override
    public T getValue(Identifier id) {
        return byName.get(id);
    }

    @Override
    public Identifier getKey(T value) {
        var entry = byValue.get(value);
        return entry == null ? null : entry.key().identifier();
    }

    @Override
    public Optional<ResourceKey<T>> getResourceKey(T value) {
        var entry = byValue.get(value);
        return entry == null ? Optional.empty() : Optional.of(entry.key());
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
        frozen = true;
        return this;
    }
}
