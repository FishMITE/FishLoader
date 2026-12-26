package net.minecraft.data.tags;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.data.BlockTagsProvider;

/** Copy the entries already added to a block tag, with explicit mappings for both items and nested tags. */
public abstract class BlockItemTagsProvider<B,I> extends BlockTagsProvider<B> {
    private final ResourceKey<Registry<I>> items = ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("item"));
    private final Map<TagKey<I>, TagAppender<I>> builders = new LinkedHashMap<>();

    protected BlockItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup) {
        super(output, lookup);
    }

    protected final TagAppender<I> itemTag(Identifier id) {
        return builders.computeIfAbsent(TagKey.create(items, id), TagAppender::new);
    }

    protected final void copy(Identifier from, Identifier to, Function<Identifier, Identifier> itemMapping,
                              Function<Identifier, Identifier> nestedMapping) {
        tag(from).copyTo(itemTag(to), itemMapping, nestedMapping);
    }

    @Override public String getName() { return "Tags/block_and_item"; }

    @Override public final CompletableFuture<?> run(CachedOutput cache) {
        builders.clear();
        return super.run(cache).thenCompose(ignored -> TagsProvider.write(output, cache, builders));
    }
}
