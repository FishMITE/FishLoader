package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;

/** The same type dispatch is used by the headless generator and startup loader. */
public sealed interface RecipeDefinition permits CraftingDefinition, SmeltingDefinition {
    Identifier result();
    int count();

    Codec<RecipeDefinition> CODEC = Codec.STRING.dispatch("type", recipe -> switch (recipe) {
        case CraftingDefinition craft -> craft.pattern().isEmpty() ? "minecraft:crafting_shapeless" : "minecraft:crafting_shaped";
        case SmeltingDefinition ignored -> "minecraft:smelting";
    }, type -> switch (type) {
        case "minecraft:crafting_shaped" -> CraftingDefinition.SHAPED;
        case "minecraft:crafting_shapeless" -> CraftingDefinition.SHAPELESS;
        case "minecraft:smelting" -> SmeltingDefinition.MAP_CODEC;
        default -> throw new IllegalArgumentException("Unsupported recipe type " + type);
    });
}
