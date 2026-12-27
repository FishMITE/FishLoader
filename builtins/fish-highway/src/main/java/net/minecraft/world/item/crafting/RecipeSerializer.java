package net.minecraft.world.item.crafting;

import com.mojang.serialization.MapCodec;

public record RecipeSerializer<T>(MapCodec<T> codec) {}
