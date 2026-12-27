package net.minecraft.data.recipes;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;

public final class ShapelessRecipeBuilder implements RecipeBuilder {
    private final Identifier result;
    private final int count;
    private final List<Ingredient> inputs = new ArrayList<>();

    private ShapelessRecipeBuilder(Identifier result, int count) { this.result = result; this.count = count; }
    public static ShapelessRecipeBuilder shapeless(Identifier result, int count) { return new ShapelessRecipeBuilder(result, count); }
    public static ShapelessRecipeBuilder shapeless(Identifier result) { return shapeless(result, 1); }
    public ShapelessRecipeBuilder requires(Identifier item) { return requires(Ingredient.of(item)); }
    public ShapelessRecipeBuilder requires(TagKey<?> tag) { return requires(Ingredient.of(tag)); }
    public ShapelessRecipeBuilder requires(Ingredient input) { inputs.add(input); return this; }
    private Optional<Identifier> tier = Optional.empty();
    public ShapelessRecipeBuilder workbenchTier(Identifier id) {
        tier = Optional.of(id);
        return this;
    }
    public CraftingDefinition build() { return new CraftingDefinition(List.of(), Map.of(), inputs, result, count, tier); }
}
