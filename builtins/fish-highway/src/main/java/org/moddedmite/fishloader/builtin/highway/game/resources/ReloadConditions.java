package org.moddedmite.fishloader.builtin.highway.game.resources;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.neoforge.common.conditions.ConditionContext;

/** Supplies the host mod list and releases the pending lookup when preparation ends. */
public final class ReloadConditions extends ConditionContext {
    private static final class View implements HolderGetter.Provider {
        private HolderLookup.Provider lookup;

        @Override public <T> Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
            return lookup.lookup(key);
        }
    }

    private final View view;
    private final HolderLookup.Provider committed;
    private final Predicate<String> mods;
    private final boolean available;

    public ReloadConditions(HolderLookup.Provider lookup, Predicate<String> mods, boolean available) {
        this(new View(), List.of(), lookup, mods, available);
    }

    public ReloadConditions(HolderLookup.Provider lookup, Predicate<String> mods) {
        this(lookup, mods, true);
    }

    public static ReloadConditions beforeTags(HolderLookup.Provider lookup, Predicate<String> mods) {
        return new ReloadConditions(lookup, mods, false);
    }

    public ReloadConditions(List<Registry.PendingTags<?>> updates, HolderLookup.Provider lookup, Predicate<String> mods) {
        this(new View(), updates, lookup, mods, true);
    }

    private ReloadConditions(View view, List<Registry.PendingTags<?>> updates, HolderLookup.Provider lookup,
                             Predicate<String> mods, boolean available) {
        super(updates, view, FeatureFlagSet.of());
        this.view = view;
        this.committed = lookup;
        this.mods = mods;
        this.available = available;
        view.lookup = lookup;
        if (!updates.isEmpty()) {
            var access = lookup instanceof RegistryAccess.Frozen frozen ? frozen
                    : new RegistryAccess.ImmutableRegistryAccess(lookup.listRegistries().map(r -> (Registry<?>) r).toList()).freeze();
            view.lookup = HolderLookup.Provider.create(TagLoader.buildUpdatedLookups(access, updates).stream());
        }
    }

    @Override public HolderLookup.Provider registries() { return view.lookup; }
    @Override public boolean isModLoaded(String modId) { return mods.test(modId); }

    @Override public <T> boolean isTagLoaded(TagKey<T> key) {
        if (!available) throw new UnsupportedOperationException("Cannot query tags before binding: " + key);
        return super.isTagLoaded(key);
    }

    @Override public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
        if (!available) throw new UnsupportedOperationException("Cannot query tags before binding: " + key);
        return super.getTag(key);
    }

    @Override public void clear() {
        super.clear();
        view.lookup = committed;
    }
}
