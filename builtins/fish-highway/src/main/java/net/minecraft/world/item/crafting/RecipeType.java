package net.minecraft.world.item.crafting;

public interface RecipeType<T extends Recipe<?>> {
    RecipeType<Recipe<?>> CRAFTING = new RecipeType<>() {};
    RecipeType<Recipe<?>> SMELTING = new RecipeType<>() {};
}
