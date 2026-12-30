package net.neoforged.neoforge.registries;

import java.util.Objects;
import java.util.ArrayList;
import net.neoforged.neoforge.registries.callback.*;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.core.DefaultedMappedRegistry;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/** Configures a static registry or a fresh datapack registry snapshot. */
public final class RegistryBuilder<T> {
    private final ResourceKey<? extends Registry<T>> key;
    private int maxId = Integer.MAX_VALUE - 1;

    public RegistryBuilder(ResourceKey<? extends Registry<T>> key) {
        this.key = Objects.requireNonNull(key);
    }

    public RegistryBuilder<T> maxId(int maxId) {
        if (maxId < 0) throw new IllegalArgumentException("Negative registry max ID");
        this.maxId = maxId;
        return this;
    }

    private Identifier defaultKey;
    private boolean sync, intrusive;
    private boolean checkRegistration = true;
    private final ArrayList<RegistryCallback<T>> callbacks = new ArrayList<>();

    public RegistryBuilder<T> defaultKey(Identifier id) { defaultKey = Objects.requireNonNull(id); return this; }
    public RegistryBuilder<T> defaultKey(ResourceKey<T> name) {
        if (!name.isFor(key)) throw new IllegalArgumentException("Foreign default " + name);
        return defaultKey(name.identifier());
    }
    public RegistryBuilder<T> withIntrusiveHolders() { intrusive = true; return this; }
    public RegistryBuilder<T> sync(boolean value) { sync = value; return this; }
    public RegistryBuilder<T> disableRegistrationCheck() { checkRegistration = false; return this; }
    public RegistryBuilder<T> callback(RegistryCallback<T> callback) {
        callbacks.add(Objects.requireNonNull(callback));
        return this;
    }
    public RegistryBuilder<T> onAdd(AddCallback<T> callback) { return callback(callback); }
    public RegistryBuilder<T> onBake(BakeCallback<T> callback) { return callback(callback); }
    public RegistryBuilder<T> onClear(ClearCallback<T> callback) { return callback(callback); }

    public Registry<T> create() {
        var registry = create(Set.of());
        if (checkRegistration) RegistryManager.track(registry);
        return registry;
    }

    /** Datapack loading owns the lifetime of predeclared snapshots. */
    public MappedRegistry<T> create(Set<Identifier> selected) {
        MappedRegistry<T> registry = defaultKey == null
                ? new MappedRegistry<T>(key, selected, maxId, sync, intrusive) {}
                : new DefaultedMappedRegistry<T>(defaultKey, key, selected, maxId, sync, intrusive) {};
        callbacks.forEach(registry::addCallback);
        return registry;
    }
}
