package net.minecraft.data.tags;

import com.mojang.serialization.JsonOps;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagKey;

public abstract class TagsProvider<T> implements DataProvider {
    protected final PackOutput output;
    private final ResourceKey<? extends Registry<T>> registry;
    private final CompletableFuture<HolderLookup.Provider> lookup;
    private final Map<TagKey<T>, TagAppender<T>> builders = new LinkedHashMap<>();

    protected TagsProvider(PackOutput output, ResourceKey<? extends Registry<T>> registry,
                           CompletableFuture<HolderLookup.Provider> lookup) {
        this.output = output;
        this.registry = registry;
        this.lookup = lookup;
    }

    protected abstract void addTags(HolderLookup.Provider lookup);

    protected final TagAppender<T> tag(TagKey<T> key) {
        if (!key.isFor(registry)) throw new IllegalArgumentException("Foreign tag " + key);
        return builders.computeIfAbsent(key, TagAppender::new);
    }

    protected final TagAppender<T> tag(Identifier id) { return tag(TagKey.create(registry, id)); }

    @Override public String getName() { return "Tags/" + registry.identifier(); }

    @Override public CompletableFuture<?> run(CachedOutput cache) {
        return lookup.thenCompose(provider -> {
            builders.clear();
            addTags(provider);
            return write(output, cache, builders);
        });
    }

    static <E> CompletableFuture<?> write(PackOutput output, CachedOutput sink, Map<TagKey<E>, TagAppender<E>> entries) {
        return CompletableFuture.allOf(entries.entrySet().stream().map(entry -> {
            var key = entry.getKey();
            var conditions = entry.getValue().conditions();
            var cache = sink.withConditions(conditions);
            var path = output.createPathProvider(PackOutput.Target.DATA_PACK, "tags/" + key.registry().identifier().getPath());
            var file = entry.getValue().build();
            for (int i = 0; i < file.values().size(); i++) {
                var value = file.values().get(i);
                cache.registry(key.identifier(), "values[" + i + "]", key.registry().identifier().getPath(),
                        value.id(), value.nested(), !value.required());
            }
            var json = TagFile.CODEC.encodeStart(JsonOps.INSTANCE, file).getOrThrow();
            return DataProvider.saveStable(cache, json, path.json(key.identifier()), conditions);
        }).toArray(CompletableFuture[]::new));
    }
}
