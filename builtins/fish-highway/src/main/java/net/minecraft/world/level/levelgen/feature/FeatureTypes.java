package net.minecraft.world.level.levelgen.feature;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.InlineTypes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** Per-loader feature definitions. Resolve state IDs during reload, before publishing the snapshot. */
public final class FeatureTypes<S> {
    public interface Definition<S> {
        MapCodec<? extends Definition<S>> codec();
        Feature<S> compile(Function<Identifier,S> states);
    }

    private final InlineTypes<Definition<S>> types = new InlineTypes<>("feature",
            Set.of("minecraft:simple_block","minecraft:replace_single_block","minecraft:ore","minecraft:tree",
                    "minecraft:no_op","minecraft:sequence","minecraft:simple_random_selector",
                    "minecraft:random_selector","minecraft:weighted_random_selector",
                    "minecraft:scattered_ore","minecraft:disk","minecraft:block_column",
                    "minecraft:block_blob","minecraft:geode","minecraft:spring_feature",
                    "minecraft:lake","minecraft:vegetation_patch","minecraft:template"),
            Definition::codec);

    public FeatureTypes<S> register(Identifier id, MapCodec<? extends Definition<S>> codec) {
        types.register(id,codec);
        return this;
    }

    public boolean supports(Identifier id) { return types.supports(id); }

    public Codec<Definition<S>> freeze() { return types.freeze(); }
}
