package net.minecraft.data.recipes;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponentPatch;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;

public final class ShapedRecipeBuilder implements RecipeBuilder {
    private final Identifier result;
    private final ComponentData components = new ComponentData();

    public <T> ShapedRecipeBuilder component(ComponentData.Key<T> key, T value) {
        components.set(key, value);
        return this;
    }

    public <T> ShapedRecipeBuilder component(DataComponentType<T> type, T value) {
        components.set(type, value);
        return this;
    }

    public ShapedRecipeBuilder components(ComponentData data) {
        components.apply(data);
        return this;
    }

    public ShapedRecipeBuilder removeComponent(ComponentData.Key<?> key) {
        components.remove(key);
        return this;
    }

    public ShapedRecipeBuilder components(DataComponentPatch patch) {
        components.apply(patch);
        return this;
    }

    public ShapedRecipeBuilder removeComponent(DataComponentType<?> type) {
        components.remove(type);
        return this;
    }

    public <T> ShapedRecipeBuilder component(Identifier id, com.mojang.serialization.Codec<T> codec, T value) {
        components.set(id, codec, value);
        return this;
    }

    public ShapedRecipeBuilder removeComponent(Identifier id) {
        components.remove(id);
        return this;
    }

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
    public CraftingDefinition build() { return new CraftingDefinition(rows, keys, List.of(), components.result(result, count), tier); }
}
