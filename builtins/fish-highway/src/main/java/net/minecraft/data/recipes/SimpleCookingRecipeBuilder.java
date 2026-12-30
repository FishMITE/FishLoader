package net.minecraft.data.recipes;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponentPatch;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;
import org.moddedmite.fishloader.builtin.highway.api.SmeltingDefinition;

public final class SimpleCookingRecipeBuilder implements RecipeBuilder {
    private final Ingredient input;
    private final Identifier result;
    private final ComponentData components = new ComponentData();

    public <T> SimpleCookingRecipeBuilder component(ComponentData.Key<T> key, T value) {
        components.set(key, value);
        return this;
    }

    public <T> SimpleCookingRecipeBuilder component(DataComponentType<T> type, T value) {
        components.set(type, value);
        return this;
    }

    public SimpleCookingRecipeBuilder components(ComponentData data) {
        components.apply(data);
        return this;
    }

    public SimpleCookingRecipeBuilder removeComponent(ComponentData.Key<?> key) {
        components.remove(key);
        return this;
    }

    public SimpleCookingRecipeBuilder components(DataComponentPatch patch) {
        components.apply(patch);
        return this;
    }

    public SimpleCookingRecipeBuilder removeComponent(DataComponentType<?> type) {
        components.remove(type);
        return this;
    }

    public <T> SimpleCookingRecipeBuilder component(Identifier id, com.mojang.serialization.Codec<T> codec, T value) {
        components.set(id, codec, value);
        return this;
    }

    public SimpleCookingRecipeBuilder removeComponent(Identifier id) {
        components.remove(id);
        return this;
    }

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
        return new SmeltingDefinition(input, components.result(result, count), heatLevel);
    }
}
