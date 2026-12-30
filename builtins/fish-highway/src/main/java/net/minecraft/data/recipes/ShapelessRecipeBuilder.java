package net.minecraft.data.recipes;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponentPatch;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;

public final class ShapelessRecipeBuilder implements RecipeBuilder {
    private final Identifier result;
    private final ComponentData components = new ComponentData();

    public <T> ShapelessRecipeBuilder component(ComponentData.Key<T> key, T value) {
        components.set(key, value);
        return this;
    }

    public <T> ShapelessRecipeBuilder component(DataComponentType<T> type, T value) {
        components.set(type, value);
        return this;
    }

    public ShapelessRecipeBuilder components(ComponentData data) {
        components.apply(data);
        return this;
    }

    public ShapelessRecipeBuilder removeComponent(ComponentData.Key<?> key) {
        components.remove(key);
        return this;
    }

    public ShapelessRecipeBuilder components(DataComponentPatch patch) {
        components.apply(patch);
        return this;
    }

    public ShapelessRecipeBuilder removeComponent(DataComponentType<?> type) {
        components.remove(type);
        return this;
    }

    public <T> ShapelessRecipeBuilder component(Identifier id, com.mojang.serialization.Codec<T> codec, T value) {
        components.set(id, codec, value);
        return this;
    }

    public ShapelessRecipeBuilder removeComponent(Identifier id) {
        components.remove(id);
        return this;
    }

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
    public CraftingDefinition build() { return new CraftingDefinition(List.of(), Map.of(), inputs, components.result(result, count), tier); }
}
