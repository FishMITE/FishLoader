package net.minecraft.world.level.levelgen.placement;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.InlineTypes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** Per-loader placement modifier definitions. Resolve state IDs during reload, before publishing the snapshot. */
public final class PlacementModifierTypes<S> {
    public interface Definition<S> {
        MapCodec<? extends Definition<S>> codec();
        PlacementModifier<S> compile(Function<Identifier,S> states);
    }

    private final InlineTypes<Definition<S>> types = new InlineTypes<>("placement modifier",
            Set.of("minecraft:height_range","minecraft:block_predicate_filter","minecraft:random_chance",
                    "minecraft:count","minecraft:in_square","minecraft:rarity_filter","fish:offset"),
            Definition::codec);

    public PlacementModifierTypes<S> register(Identifier id, MapCodec<? extends Definition<S>> codec) {
        types.register(id,codec);
        return this;
    }

    public Codec<Definition<S>> freeze() { return types.freeze(); }
}
