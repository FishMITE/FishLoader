package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Objects;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;

/** A single input item per operation. The host furnace controls burn rate and allowable fuels. */
public record SmeltingDefinition(Ingredient ingredient, Result output, int heatLevel) implements RecipeDefinition {
    public SmeltingDefinition(Ingredient ingredient, Identifier result, int count, int heatLevel) {
        this(ingredient, new Result(result, count, java.util.Map.of()), heatLevel);
    }

    public SmeltingDefinition {
        Objects.requireNonNull(ingredient);
        Objects.requireNonNull(output);
        if (heatLevel < 1 || heatLevel > 127) throw new IllegalArgumentException("Invalid heat level " + heatLevel);
    }

    public static final MapCodec<SmeltingDefinition> MAP_CODEC = Codec.mapPair(
            Ingredient.CODEC.fieldOf("ingredient"), Codec.mapPair(Result.CODEC.fieldOf("result"),
                    Codec.intRange(1, 127).optionalFieldOf("fish:heat_level", 1)))
            .xmap(p -> new SmeltingDefinition(p.getFirst(), p.getSecond().getFirst(), p.getSecond().getSecond()),
                    d -> Pair.of(d.ingredient, Pair.of(d.output, d.heatLevel)));
}
