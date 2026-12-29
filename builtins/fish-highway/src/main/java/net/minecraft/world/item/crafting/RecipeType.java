package net.minecraft.world.item.crafting;

public interface RecipeType<T extends Recipe<?>> {
    RecipeType<CraftingRecipe> CRAFTING = new RecipeType<>() {};
    RecipeType<SmeltingRecipe> SMELTING = new RecipeType<>() {};
}
