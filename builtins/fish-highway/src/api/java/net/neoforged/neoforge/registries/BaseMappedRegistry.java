/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.registries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.callback.AddCallback;
import net.neoforged.neoforge.registries.callback.BakeCallback;
import net.neoforged.neoforge.registries.callback.ClearCallback;
import net.neoforged.neoforge.registries.callback.RegistryCallback;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.holdersets.AnyHolderSet;

public abstract class BaseMappedRegistry<T> implements Registry<T> {
    protected final List<AddCallback<T>> addCallbacks = new ArrayList<>();
    protected final List<BakeCallback<T>> bakeCallbacks = new ArrayList<>();
    protected final List<ClearCallback<T>> clearCallbacks = new ArrayList<>();
    protected final Map<Identifier, Identifier> aliases = new HashMap<>();
    private final Optional<AnyHolderSet<T>> completeSet = Optional.of(new AnyHolderSet<>(this));

    protected int maxId = Integer.MAX_VALUE - 1;
    protected boolean sync;

    void setSync(boolean sync) {
        this.sync = sync;
    }

    @Override
    public boolean doesSync() {
        return this.sync;
    }

    void setMaxId(int maxId) {
        this.maxId = maxId;
    }

    @Override
    public int getMaxId() {
        return this.maxId;
    }

    @Override
    public void addCallback(RegistryCallback<T> callback) {
        if (callback instanceof AddCallback<T> addCallback)
            this.addCallbacks.add(addCallback);
        if (callback instanceof BakeCallback<T> bakeCallback)
            this.bakeCallbacks.add(bakeCallback);
        if (callback instanceof ClearCallback<T> clearCallback)
            this.clearCallbacks.add(clearCallback);
    }

    @Override
    public void addAlias(Identifier from, Identifier to) {
        this.validateWrite();
        if (from.equals(to))
            return;
        if (this.aliases.containsKey(from)) {
            Identifier old = this.aliases.get(from);
            if (!old.equals(to))
                throw new IllegalArgumentException("Duplicate alias with key \"" + from + "\" attempting to map to \"" + to + "\", found existing mapping \"" + old + "\"");
        }
        if (resolve(to).equals(from))
            throw new IllegalArgumentException("Infinite alias loop detected: from " + from + " to " + to);
        this.aliases.put(from, to);
    }

    @Override
    public Identifier resolve(Identifier name) {
        if (this.keySet().contains(name))
            return name;

        Identifier alias = this.aliases.get(name);
        if (alias == null)
            return name;

        return resolve(alias);
    }

    @Override
    public ResourceKey<T> resolve(ResourceKey<T> key) {
        Identifier resolvedName = resolve(key.identifier());
        // Try to reuse the key if possible
        return resolvedName == key.identifier() ? key : ResourceKey.create(this.key(), resolvedName);
    }

    @Override
    public int getId(ResourceKey<T> key) {
        return this.getId(this.getValue(key));
    }

    @Override
    public int getId(Identifier name) {
        return this.getId(this.getValue(name));
    }

    protected abstract void validateWrite();

    protected void clear() {
        this.clearCallbacks.forEach(clearCallback -> clearCallback.onClear(this));
        this.aliases.clear();
    }

    /**
     * Register a key <-> ID mapping.
     * <b>The IDs must be registered in increasing order.</b>
     */
    protected abstract void registerIdMapping(ResourceKey<T> key, int id);

    protected abstract void unfreeze(boolean clearTags);

    protected final void validateIdInRange(int newId) {
        if (newId > this.getMaxId()) {
            throw new IllegalStateException(String.format(Locale.ENGLISH, "Invalid id %d - maximum id range of %d exceeded.", newId, this.getMaxId()));
        }
    }

    @Override
    public <A> A getData(DataMapType<T, A> type, ResourceKey<T> key) {
        return this.getDataMap(type).get(key);
    }

    public abstract Map<DataMapType<T, ?>, Map<ResourceKey<T>, ?>> getDataMaps();

    @Override
    public Optional<AnyHolderSet<T>> getCompleteHolderSet() {
        return this.completeSet;
    }
}
