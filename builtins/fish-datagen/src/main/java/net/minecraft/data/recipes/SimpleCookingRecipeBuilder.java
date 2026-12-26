package net.minecraft.data.recipes;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;
import org.moddedmite.fishloader.builtin.highway.api.SmeltingDefinition;

public final class SimpleCookingRecipeBuilder implements RecipeBuilder {
    private final Ingredient input;
    private final Identifier result;
    private int count = 1;
    private int heatLevel = 1;

    private SimpleCookingRecipeBuilder(Ingredient input, Identifier result) {
        this.input = input;
        this.result = result;
    }

    public static SimpleCookingRecipeBuilder smelting(Ingredient input, Identifier result) {
        return new SimpleCookingRecipeBuilder(input, result);
    }

    public static SimpleCookingRecipeBuilder smelting(Identifier input, Identifier result) {
        return smelting(Ingredient.of(input), result);
    }

    public static SimpleCookingRecipeBuilder smelting(TagKey<?> input, Identifier result) {
        return smelting(Ingredient.of(input), result);
    }

    public SimpleCookingRecipeBuilder count(int count) {
        this.count = count;
        return this;
    }

    public SimpleCookingRecipeBuilder heatLevel(int minimum) {
        this.heatLevel = minimum;
        return this;
    }

    @Override public SmeltingDefinition build() {
        return new SmeltingDefinition(input, result, count, heatLevel);
    }
}
