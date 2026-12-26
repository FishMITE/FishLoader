package net.neoforged.neoforge.common.conditions;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.TagKey;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/** A lookup for one data load. The caller supplies mod availability, including aliases. */
public record ConditionContext(HolderLookup.Provider registries, Predicate<String> loadedMods,
                               boolean tagsAvailable) implements ICondition.IContext {
    public ConditionContext {
        Objects.requireNonNull(registries);
        Objects.requireNonNull(loadedMods);
    }

    public ConditionContext(HolderLookup.Provider registries, Predicate<String> loadedMods) {
        this(registries, loadedMods, true);
    }

    public static ConditionContext beforeTags(HolderLookup.Provider registries, Predicate<String> loadedMods) {
        return new ConditionContext(registries, loadedMods, false);
    }

    @Override public boolean isModLoaded(String modid) { return loadedMods.test(modid); }

    private <T> Optional<HolderSet.Named<T>> tag(TagKey<T> key) {
        if (!tagsAvailable) throw new UnsupportedOperationException("Cannot query tags before binding: " + key);
        return registries.lookupRegistry(key.registry()).flatMap(registry -> registry.getTag(key));
    }

    @Override public <T> boolean isTagLoaded(TagKey<T> key) { return tag(key).isPresent(); }

    @Override public <T> List<Holder<T>> getTag(TagKey<T> key) {
        return tag(key).map(HolderSet.Named::contents).orElse(List.of());
    }
}
