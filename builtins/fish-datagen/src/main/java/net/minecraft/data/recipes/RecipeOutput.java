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

    default <T> void accept(Identifier id, Identifier serializer, com.mojang.serialization.MapCodec<T> codec,
                            T value, ICondition... conditions) {
        var body = codec.codec().encodeStart(com.mojang.serialization.JsonOps.INSTANCE, value).getOrThrow().getAsJsonObject();
        if (body.has("type") || body.has("neoforge:conditions")) throw new IllegalArgumentException("Reserved recipe fields");
        body.addProperty("type", serializer.toString());
        acceptEncoded(id, body, conditions);
    }

    default void acceptEncoded(Identifier id, com.google.gson.JsonObject body, ICondition... conditions) {
        throw new UnsupportedOperationException("Output cannot carry custom recipes");
    }

    default Identifier defaultId(Identifier id) { return id; }

    default RecipeOutput withConditions(ICondition... conditions) {
        return RecipeOutputWrapper.singleUse(this, builder -> builder.withConditions(conditions));
    }

    default ScopedRecipeOutput withContext(UnaryOperator<RecipeContextBuilder> configure) {
        return RecipeOutputWrapper.withContext(this, configure);
    }
}
