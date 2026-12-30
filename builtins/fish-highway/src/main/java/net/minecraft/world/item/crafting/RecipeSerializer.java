package net.minecraft.world.item.crafting;

import com.mojang.serialization.MapCodec;

public record RecipeSerializer<T extends Recipe<?>>(MapCodec<T> codec) {}
