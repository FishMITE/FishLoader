package net.neoforged.neoforge.common.data;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public abstract class BlockTagsProvider<T> extends TagsProvider<T> {
    protected BlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup) {
        super(output, ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block")), lookup);
    }
}
