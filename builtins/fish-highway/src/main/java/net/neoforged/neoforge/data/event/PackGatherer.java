package net.neoforged.neoforge.data.event;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;

public interface PackGatherer {
    <T extends DataProvider> T addProvider(DataProvider.Factory<T> factory);

    interface WithRegistries extends PackGatherer {
        CompletableFuture<HolderLookup.Provider> registries();

        default <T extends DataProvider> T addProvider(FactoryWithRegistries<T> factory) {
            return addProvider(output -> factory.create(output, registries()));
        }
    }

    @FunctionalInterface
    interface FactoryWithRegistries<T extends DataProvider> {
        T create(PackOutput output, CompletableFuture<HolderLookup.Provider> registries);
    }
}
