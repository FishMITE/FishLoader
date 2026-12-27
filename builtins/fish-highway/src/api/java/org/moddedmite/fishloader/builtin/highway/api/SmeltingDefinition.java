package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Objects;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;

/** A single input item per operation. The host furnace controls burn rate and allowable fuels. */
public record SmeltingDefinition(Ingredient ingredient, Identifier result, int count, int heatLevel)
        implements RecipeDefinition {
    public SmeltingDefinition {
        Objects.requireNonNull(ingredient);
        if (result.getPath().isEmpty() || count < 1 || count > 64)
            throw new IllegalArgumentException("Invalid smelting result " + result + " x " + count);
        if (heatLevel < 1 || heatLevel > 127) throw new IllegalArgumentException("Expected heat level 1–127, got " + heatLevel);
    }

    public static final MapCodec<SmeltingDefinition> MAP_CODEC = Codec.mapPair(
            Ingredient.CODEC.fieldOf("ingredient"), Codec.mapPair(CraftingDefinition.RESULT,
                    Codec.intRange(1, 127).optionalFieldOf("fish:heat_level", 1)))
            .xmap(p -> new SmeltingDefinition(p.getFirst(), p.getSecond().getFirst().getFirst(),
                            p.getSecond().getFirst().getSecond(), p.getSecond().getSecond()),
                    d -> Pair.of(d.ingredient, Pair.of(Pair.of(d.result, d.count), d.heatLevel)));
}
