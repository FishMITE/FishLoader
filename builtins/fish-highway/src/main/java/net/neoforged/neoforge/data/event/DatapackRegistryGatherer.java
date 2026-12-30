package net.neoforged.neoforge.data.event;

import java.util.function.Function;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.advancements.AdvancementProvider;
import net.minecraft.data.advancements.AdvancementSubProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.core.registries.MultiRegistryBootstrap;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

public interface DatapackRegistryGatherer {
    <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, SingleRegistryBootstrap<T> bootstrap);

    DatapackRegistryGatherer add(MultiRegistryBootstrap bootstrap);

    default DatapackRegistryGatherer recipe(Function<BootstrapContext<Recipe<?>>, ? extends RecipeProvider> factory) {
        return add(Registries.RECIPE, RecipeProvider.asBootstrap(factory));
    }

    default DatapackRegistryGatherer lootTable(LootTableProvider.SubProviderEntry subProvider, LootTableProvider.SubProviderEntry... subProviders) {
        this.add(Registries.LOOT_TABLE, new LootTableProvider(Set.of(), createList(subProvider, subProviders)));
        return this;
    }

    default DatapackRegistryGatherer advancement(AdvancementSubProvider.Factory subProvider, AdvancementSubProvider.Factory... subProviders) {
        this.add(Registries.ADVANCEMENT, new AdvancementProvider(createList(subProvider, subProviders)));
        return this;
    }

    @SafeVarargs
    private static <T> List<T> createList(T first, T... elements) {
        return Stream.concat(Stream.of(first), Arrays.stream(elements)).toList();
    }
}
