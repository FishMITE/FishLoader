package net.minecraft.data.recipes;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.RecipeContextBuilder;
import net.neoforged.neoforge.common.data.RecipeOutputWrapper;
import net.neoforged.neoforge.common.data.ScopedRecipeOutput;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;

import java.util.function.UnaryOperator;

@FunctionalInterface
public interface RecipeOutput {
    void accept(Identifier id, RecipeDefinition recipe);

    default void accept(Identifier id, RecipeDefinition recipe, ICondition... conditions) {
        if (conditions.length != 0) throw new UnsupportedOperationException("Output cannot carry recipe conditions");
        accept(id, recipe);
    }

    default Identifier defaultId(Identifier id) { return id; }

    default RecipeOutput withConditions(ICondition... conditions) {
        return RecipeOutputWrapper.singleUse(this, builder -> builder.withConditions(conditions));
    }

    default ScopedRecipeOutput withContext(UnaryOperator<RecipeContextBuilder> configure) {
        return RecipeOutputWrapper.withContext(this, configure);
    }
}
