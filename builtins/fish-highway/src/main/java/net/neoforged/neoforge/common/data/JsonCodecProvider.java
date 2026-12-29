package net.neoforged.neoforge.common.data;

import com.mojang.serialization.Codec;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.WithConditions;

public abstract class JsonCodecProvider<T> implements DataProvider {
    protected final PackOutput.PathProvider pathProvider;
    protected final CompletableFuture<HolderLookup.Provider> lookupProvider;
    protected final String modid;
    protected final String directory;
    protected final Codec<T> codec;
    protected final Map<Identifier, WithConditions<T>> entries = new LinkedHashMap<>();
    protected HolderLookup.Provider registries;

    protected JsonCodecProvider(PackOutput output, PackOutput.Target target, String directory, Codec<T> codec,
                                CompletableFuture<HolderLookup.Provider> lookupProvider) {
        this(output, target, output.getModIdOrThrow(), directory, codec, lookupProvider);
    }

    protected JsonCodecProvider(PackOutput output, PackOutput.Target target, String modid, String directory,
                                Codec<T> codec, CompletableFuture<HolderLookup.Provider> lookupProvider) {
        this.pathProvider = output.createPathProvider(target, Objects.requireNonNull(directory, "directory"));
        this.modid = Objects.requireNonNull(modid, "modid");
        this.directory = directory;
        this.codec = Objects.requireNonNull(codec, "codec");
        this.lookupProvider = Objects.requireNonNull(lookupProvider, "lookupProvider");
    }

    protected abstract void gather();

    @Override
    public String getName() {
        return directory + " generator for " + modid;
    }

    public void unconditional(Identifier id, T value) {
        put(id, new WithConditions<>(List.of(), Objects.requireNonNull(value, "value")));
    }

    public void conditionally(Identifier id, T value, ICondition... conditions) {
        put(id, new WithConditions<>(List.of(conditions), Objects.requireNonNull(value, "value")));
    }

    public void conditionally(Identifier id, Consumer<WithConditions.Builder<T>> configurator) {
        var builder = new WithConditions.Builder<T>();
        configurator.accept(builder);
        put(id, builder.build());
    }

    private void put(Identifier id, WithConditions<T> value) {
        if (entries.putIfAbsent(Objects.requireNonNull(id, "id"), value) != null) {
            throw new IllegalArgumentException("Duplicate entry " + id + " in " + directory);
        }
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        return lookupProvider.thenCompose(provider -> {
            this.registries = provider;
            this.entries.clear();
            gather();
            var ops = provider.jsonOps();
            var tasks = new ArrayList<CompletableFuture<?>>();
            entries.forEach((id, entry) -> {
                var path = pathProvider.json(id);
                var json = codec.encodeStart(ops, entry.carrier())
                        .getOrThrow(error -> new IllegalArgumentException("Failed to encode " + path + ": " + error));
                var guards = entry.conditions();
                tasks.add(DataProvider.saveStable(cache.withConditions(guards), json, path, guards));
            });
            return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
        });
    }
}
