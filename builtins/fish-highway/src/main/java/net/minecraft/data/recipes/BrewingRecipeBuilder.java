package net.minecraft.data.recipes;

import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;

/** Writes fish:brewing without loading the game registries in datagen. */
public final class BrewingRecipeBuilder {
    private final JsonObject body = new JsonObject();

    public BrewingRecipeBuilder(Ingredient bottle, Ingredient catalyst, Identifier result) {
        body.addProperty("type","fish:brewing");
        input("bottle",bottle);
        input("ingredient",catalyst);
        body.addProperty("result",result.toString());
    }

    private void input(String name,Ingredient value) {
        body.add(name, Ingredient.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, value).getOrThrow());
    }

    private BrewingRecipeBuilder number(String key,int value,int min) {
        if (value < min || value > 32767) throw new IllegalArgumentException(key);
        body.addProperty(key,value);
        return this;
    }
    public BrewingRecipeBuilder time(int ticks) { return number("time",ticks,1); }
    public BrewingRecipeBuilder subtype(int value) { return number("subtype",value,-1); }
    public BrewingRecipeBuilder resultSubtype(int value) { return number("result_subtype",value,0); }
    public BrewingRecipeBuilder remainder(Identifier id) {
        body.addProperty("remainder",id.toString());
        return this;
    }
    public void save(RecipeOutput out,Identifier id,ICondition... conditions) {
        out.acceptEncoded(id,body.deepCopy(),conditions);
    }
}
