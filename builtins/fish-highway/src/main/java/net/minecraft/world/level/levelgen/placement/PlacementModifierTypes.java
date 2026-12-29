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
                    "minecraft:count","minecraft:in_square","minecraft:rarity_filter","fish:offset",
                    "minecraft:biome","minecraft:heightmap","minecraft:environment_scan",
                    "minecraft:surface_water_depth_filter","minecraft:surface_relative_threshold_filter",
                    "minecraft:count_on_every_layer","minecraft:noise_based_count",
                    "minecraft:noise_threshold_count","minecraft:offset","minecraft:fixed_placement"),
            Definition::codec);

    public PlacementModifierTypes<S> register(Identifier id, MapCodec<? extends Definition<S>> codec) {
        types.register(id,codec);
        return this;
    }

    public boolean supports(Identifier id) { return types.supports(id); }

    public Codec<Definition<S>> freeze() { return types.freeze(); }
}
