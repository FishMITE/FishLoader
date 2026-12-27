package net.minecraft.world.item.crafting;

import net.minecraft.ItemStack;
import net.minecraft.World;

public interface Recipe<I extends RecipeInput> {
    boolean matches(I input, World world);
    ItemStack assemble(I input);
    RecipeType<? extends Recipe<I>> getType();
    RecipeSerializer<? extends Recipe<I>> getSerializer();
}
