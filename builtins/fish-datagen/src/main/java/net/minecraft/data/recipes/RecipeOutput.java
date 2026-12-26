package net.minecraft.data.recipes;

import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;

@FunctionalInterface
public interface RecipeOutput {
    void accept(Identifier id, RecipeDefinition recipe);
}
