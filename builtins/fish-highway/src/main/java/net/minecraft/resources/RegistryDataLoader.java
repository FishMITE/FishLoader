package net.minecraft.resources;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.registries.RegistryBuilder;

public final class RegistryDataLoader {
    private RegistryDataLoader() {}

    public static final List<RegistryData<?>> RELOADABLE_REGISTRIES = List.of(
            new RegistryData<>(Registries.LOOT_TABLE, LootTable.DIRECT_CODEC),
            new RegistryData<>(Registries.PREDICATE, LootItemCondition.DIRECT_CODEC),
            new RegistryData<>(Registries.ITEM_MODIFIER, LootItemFunctions.TYPED_CODEC),
            new RegistryData<>(Registries.ADVANCEMENT, Codec.lazyInitialized(() -> Advancement.CODEC)),
            new RegistryData<>(Registries.RECIPE, Codec.lazyInitialized(() -> Recipe.DIRECT_CODEC)));

    public record RegistryData<T>(ResourceKey<? extends Registry<T>> key, Codec<T> elementCodec,
                                  RegistryValidator<T> validator, Consumer<RegistryBuilder<T>> registryBuilderConsumer) {
        public RegistryData(ResourceKey<? extends Registry<T>> key, Codec<T> codec, RegistryValidator<T> validator) {
            this(key, codec, validator, ignored -> {});
        }

        private RegistryData(ResourceKey<? extends Registry<T>> key, Codec<T> codec) {
            this(key, codec, RegistryValidator.none());
        }

        public void runWithArguments(BiConsumer<ResourceKey<? extends Registry<T>>, Codec<T>> output) {
            output.accept(key, elementCodec);
        }
    }
}
