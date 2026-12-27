package net.neoforged.neoforge.common.crafting;

public record IngredientType<T>(com.mojang.serialization.MapCodec<T> codec) {}
