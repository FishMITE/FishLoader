package net.minecraft.data.recipes;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;

public final class ShapedRecipeBuilder implements RecipeBuilder {
    private final Identifier result;
    private final int count;
    private final List<String> rows = new ArrayList<>();
    private final Map<String, Ingredient> keys = new LinkedHashMap<>();

    private ShapedRecipeBuilder(Identifier result, int count) { this.result = result; this.count = count; }
    public static ShapedRecipeBuilder shaped(Identifier result, int count) { return new ShapedRecipeBuilder(result, count); }
    public static ShapedRecipeBuilder shaped(Identifier result) { return shaped(result, 1); }
    public ShapedRecipeBuilder pattern(String row) { rows.add(row); return this; }
    public ShapedRecipeBuilder define(char key, Identifier item) { return define(key, Ingredient.of(item)); }
    public ShapedRecipeBuilder define(char key, TagKey<?> tag) { return define(key, Ingredient.of(tag)); }
    public ShapedRecipeBuilder define(char key, Ingredient input) {
        if (key == ' ' || keys.putIfAbsent(String.valueOf(key), Objects.requireNonNull(input)) != null)
            throw new IllegalArgumentException("Reserved or duplicate key " + key);
        return this;
    }
    private Optional<Identifier> tier = Optional.empty();
    public ShapedRecipeBuilder workbenchTier(Identifier id) {
        tier = Optional.of(id);
        return this;
    }
    public CraftingDefinition build() { return new CraftingDefinition(rows, keys, List.of(), result, count, tier); }
}
