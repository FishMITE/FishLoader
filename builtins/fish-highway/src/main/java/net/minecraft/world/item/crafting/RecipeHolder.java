package net.minecraft.world.item.crafting;

import net.minecraft.resources.Identifier;

public record RecipeHolder<T extends Recipe<?>>(Identifier id, T value) {}
