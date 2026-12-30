package net.minecraft.data.recipes;

import net.minecraft.data.worldgen.BootstrapContextAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.extensions.IRecipeOutputExtension;

public interface RecipeOutput extends BootstrapContextAccess, IRecipeOutputExtension {
    default void accept(ResourceKey<Recipe<?>> id, Recipe<?> recipe) {
        this.accept(id, recipe, new ICondition[0]);
    }
}
