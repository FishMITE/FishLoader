package org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.InlineTypes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;

/** Local to a pack loader or datagen bootstrap. The same codec instance identifies a type on write. */
public final class MaterialConditionTypes {
    private static final Set<String> BUILTINS = Set.of("minecraft:vertical_gradient", "minecraft:biome",
            "minecraft:steep", "fish:dry");
    private final InlineTypes<MaterialCondition> types =
            new InlineTypes<>("material condition",BUILTINS,MaterialCondition::codec);

    public MaterialConditionTypes register(Identifier id, MapCodec<? extends MaterialCondition> codec) {
        types.register(id,codec);
        return this;
    }

    public Codec<MaterialCondition> freeze() { return types.freeze(); }
}
