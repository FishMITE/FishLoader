package net.minecraft.data.recipes;

import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;

public interface RecipeBuilder {
    RecipeDefinition build();
    default void save(RecipeOutput output, Identifier id) { output.accept(id, build()); }
    default void save(RecipeOutput output, String name) {
        var id = Identifier.parse(name);
        save(output, name.contains(":") ? id : output.defaultId(id));
    }
    default void save(RecipeOutput output) {
        var recipe = build();
        output.accept(output.defaultId(recipe.result()), recipe);
    }
}
