package net.minecraft.world.item.crafting;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition.IContext;

public record RecipeSerializer<T>(MapCodec<T> codec) {
    // R196 builds its recipe index during preparation, before the pending tags bind.
    static <D, T> RecipeSerializer<T> contextual(MapCodec<D> definition, Function<T, D> getter, BiFunction<D, IContext, T> bind) {
        return new RecipeSerializer<>(RecordCodecBuilder.mapCodec(instance -> instance.group(
                definition.forGetter(getter),
                ConditionalOps.retrieveContext().forGetter(recipe -> IContext.EMPTY)
        ).apply(instance, bind)));
    }
}
