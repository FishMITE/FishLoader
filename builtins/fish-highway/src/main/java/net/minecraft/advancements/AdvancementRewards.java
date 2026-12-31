package net.minecraft.advancements;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CacheableFunction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

public record AdvancementRewards(int experience, HolderSet<LootTable> loot, List<ResourceKey<Recipe<?>>> recipes, Optional<CacheableFunction> function) {
    public static final Codec<AdvancementRewards> CODEC = RecordCodecBuilder.create(
        i -> i.group(
                Codec.INT.optionalFieldOf("experience", 0).forGetter(AdvancementRewards::experience),
                LootTable.LIST_CODEC.optionalFieldOf("loot", HolderSet.empty()).forGetter(AdvancementRewards::loot),
                Recipe.KEY_CODEC.listOf().optionalFieldOf("recipes", List.of()).forGetter(AdvancementRewards::recipes),
                CacheableFunction.CODEC.optionalFieldOf("function").forGetter(AdvancementRewards::function)
            )
            .apply(i, AdvancementRewards::new)
    );
    public static final AdvancementRewards EMPTY = new AdvancementRewards(0, HolderSet.empty(), List.of(), Optional.empty());

    public void grant(ServerPlayer player) {
        if (!recipes.isEmpty() || function.isPresent()) throw new UnsupportedOperationException("No R196 recipe book or function manager");
        if (experience != 0) player.addExperience(experience);
        if (loot.size() == 0) return;
        var params = new LootParams.Builder(player.worldObj)
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withParameter(LootContextParams.ORIGIN, net.minecraft.Vec3.createVectorHelper(player.posX, player.posY, player.posZ))
                .create(LootContextParamSets.ADVANCEMENT_REWARD);
        for (var table : loot) {
            for (var stack : table.value().getRandomItems(params)) {
                // R196 reports success even if only part of the stack fits.
                player.inventory.addItemStackToInventory(stack);
                if (stack.stackSize > 0) player.dropPlayerItem(stack);
            }
        }
    }

    public static class Builder {
        private int experience;
        private final ImmutableList.Builder<Holder<LootTable>> loot = ImmutableList.builder();
        private final ImmutableList.Builder<ResourceKey<Recipe<?>>> recipes = ImmutableList.builder();
        private Optional<Identifier> function = Optional.empty();

        public static AdvancementRewards.Builder experience(int amount) {
            return new AdvancementRewards.Builder().addExperience(amount);
        }

        public AdvancementRewards.Builder addExperience(int amount) {
            this.experience += amount;
            return this;
        }

        public static AdvancementRewards.Builder loot(Holder<LootTable> id) {
            return new AdvancementRewards.Builder().addLootTable(id);
        }

        public AdvancementRewards.Builder addLootTable(Holder<LootTable> id) {
            this.loot.add(id);
            return this;
        }

        public static AdvancementRewards.Builder recipe(ResourceKey<Recipe<?>> id) {
            return new AdvancementRewards.Builder().addRecipe(id);
        }

        public AdvancementRewards.Builder addRecipe(ResourceKey<Recipe<?>> id) {
            this.recipes.add(id);
            return this;
        }

        public static AdvancementRewards.Builder function(Identifier id) {
            return new AdvancementRewards.Builder().runs(id);
        }

        public AdvancementRewards.Builder runs(Identifier function) {
            this.function = Optional.of(function);
            return this;
        }

        public AdvancementRewards build() {
            return new AdvancementRewards(this.experience, HolderSet.direct(this.loot.build()), this.recipes.build(), this.function.map(CacheableFunction::new));
        }
    }
}
