package net.minecraft.data.recipes;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;

public class SpecialRecipeBuilder {
    private final Supplier<Recipe<?>> factory;

    public SpecialRecipeBuilder(Supplier<Recipe<?>> factory) {
        this.factory = factory;
    }

    public static SpecialRecipeBuilder special(Supplier<Recipe<?>> factory) {
        return new SpecialRecipeBuilder(factory);
    }

    public void save(RecipeOutput output, String name) {
        this.save(output, ResourceKey.create(Registries.RECIPE, Identifier.parse(name)));
    }

    public void save(RecipeOutput output, ResourceKey<Recipe<?>> id) {
        output.accept(id, this.factory.get());
    }
}
