package net.neoforged.neoforge.common.data;

import net.minecraft.data.recipes.RecipeOutput;

public interface ScopedRecipeOutput extends RecipeOutput, AutoCloseable {
    @Override void close();
}
