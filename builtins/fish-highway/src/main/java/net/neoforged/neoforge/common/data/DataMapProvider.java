package net.neoforged.neoforge.common.data;

import com.mojang.datafixers.util.Either;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.data.*;
import net.minecraft.resources.*;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.registries.datamaps.*;

public abstract class DataMapProvider implements DataProvider {
    protected final CompletableFuture<HolderLookup.Provider> lookupProvider;
    protected final PackOutput.PathProvider pathProvider;
    private final Map<DataMapType<?, ?>, Builder<?, ?>> builders = new LinkedHashMap<>();

    protected DataMapProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup) {
        lookupProvider = lookup;
        pathProvider = output.createPathProvider(PackOutput.Target.DATA_PACK, "data_maps");
    }

    protected abstract void gather(HolderLookup.Provider provider);
    public String getName() { return "Data Maps"; }

    @SuppressWarnings("unchecked")
    public <T,R> Builder<T,R> builder(DataMapType<R,T> type) {
        if (type instanceof AdvancedDataMapType<R,T,?> advanced) return builder(advanced);
        return (Builder<T,R>) builders.computeIfAbsent(type, ignored -> new Builder<>(type));
    }

    @SuppressWarnings("unchecked")
    public <T,R,V extends DataMapValueRemover<R,T>> AdvancedBuilder<T,R,V> builder(AdvancedDataMapType<R,T,V> type) {
        return (AdvancedBuilder<T,R,V>) builders.computeIfAbsent(type, ignored -> new AdvancedBuilder<>(type));
    }

    public CompletableFuture<?> run(CachedOutput cache) {
        return lookupProvider.thenCompose(lookup -> {
            builders.clear();
            gather(lookup);
            return CompletableFuture.allOf(builders.values().stream().map(b -> save(cache, lookup, b))
                    .toArray(CompletableFuture[]::new));
        });
    }

    private <T,R> CompletableFuture<?> save(CachedOutput cache, HolderLookup.Provider lookup, Builder<T,R> builder) {
        var type = builder.type;
        var registry = type.registryKey().identifier();
        String folder = registry.getNamespace().equals("minecraft") ? registry.getPath()
                : registry.getNamespace() + "/" + registry.getPath();
        var path = pathProvider.json(type.id().withPrefix(folder + "/"));
        var file = builder.build();
        file.carrier().values().forEach((target, entry) -> {
            var conditions = new ArrayList<>(file.conditions());
            conditions.addAll(entry.orElseThrow().conditions());
            var id = target.map(TagKey::location, ResourceKey::identifier);
            if (target.right().isPresent() && lookup.lookup(type.registryKey())
                    .map(r -> r.get(ResourceKey.create(type.registryKey(), id)).isPresent()).orElse(false)) return;
            cache.withConditions(conditions).registry(type.id(), "values", registry.toShortString(), id, target.left().isPresent(), false);
        });
        var json = DataMapFile.codec(type.registryKey(), type).encodeStart(lookup.jsonOps(), file.carrier())
                .getOrThrow(error -> new IllegalArgumentException(path + ": " + error));
        return DataProvider.saveStable(cache, json, path, file.conditions());
    }

    public static class Builder<T,R> {
        private final DataMapType<R,T> type;
        protected final ResourceKey<Registry<R>> registryKey;
        private final Map<Either<TagKey<R>, ResourceKey<R>>, Optional<WithConditions<DataMapEntry<T>>>> values = new LinkedHashMap<>();
        protected final List<DataMapEntry.Removal<T,R>> removals = new ArrayList<>();
        private final List<ICondition> conditions = new ArrayList<>();
        private boolean replace;

        public Builder(DataMapType<R,T> type) {
            this.type = type;
            registryKey = type.registryKey();
        }

        public Builder<T,R> add(ResourceKey<R> key, T value, boolean replace, ICondition... conditions) {
            if (!key.isFor(registryKey)) throw new IllegalArgumentException("Foreign key " + key);
            values.put(Either.right(key), Optional.of(new WithConditions<>(new DataMapEntry<>(value, replace), conditions)));
            return this;
        }

        public Builder<T,R> add(Identifier id, T value, boolean replace, ICondition... conditions) {
            return add(ResourceKey.create(registryKey, id), value, replace, conditions);
        }

        public Builder<T,R> add(Holder<R> holder, T value, boolean replace, ICondition... conditions) {
            return add(holder.unwrapKey().orElseThrow(), value, replace, conditions);
        }

        public Builder<T,R> add(TagKey<R> tag, T value, boolean replace, ICondition... conditions) {
            if (!tag.isFor(registryKey)) throw new IllegalArgumentException("Foreign tag " + tag);
            if (type instanceof AdvancedDataMapType<R,T,?> a && !a.supportsTags())
                throw new IllegalArgumentException(a.getNoTagsReason());
            values.put(Either.left(tag), Optional.of(new WithConditions<>(new DataMapEntry<>(value, replace), conditions)));
            return this;
        }

        public Builder<T,R> remove(Identifier id) {
            removals.add(new DataMapEntry.Removal<>(Either.right(ResourceKey.create(registryKey, id))));
            return this;
        }
        public Builder<T,R> remove(TagKey<R> tag) {
            removals.add(new DataMapEntry.Removal<>(Either.left(tag)));
            return this;
        }
        public Builder<T,R> remove(Holder<R> holder) {
            removals.add(new DataMapEntry.Removal<>(Either.right(holder.unwrapKey().orElseThrow())));
            return this;
        }
        public Builder<T,R> replace(boolean replace) { this.replace = replace; return this; }
        public Builder<T,R> conditions(ICondition... extra) { conditions.addAll(List.of(extra)); return this; }
        public WithConditions<DataMapFile<T,R>> build() {
            return new WithConditions<>(conditions, new DataMapFile<>(replace, values, removals));
        }
    }

    public static class AdvancedBuilder<T,R,V extends DataMapValueRemover<R,T>> extends Builder<T,R> {
        public AdvancedBuilder(AdvancedDataMapType<R,T,V> type) { super(type); }
        public AdvancedBuilder<T,R,V> remove(Identifier id, V remover) {
            removals.add(new DataMapEntry.Removal<>(Either.right(ResourceKey.create(registryKey, id)), Optional.of(remover)));
            return this;
        }
        public AdvancedBuilder<T,R,V> remove(TagKey<R> tag, V remover) {
            removals.add(new DataMapEntry.Removal<>(Either.left(tag), Optional.of(remover)));
            return this;
        }
        public AdvancedBuilder<T,R,V> remove(Holder<R> holder, V remover) {
            removals.add(new DataMapEntry.Removal<>(Either.right(holder.unwrapKey().orElseThrow()), Optional.of(remover)));
            return this;
        }
    }
}
