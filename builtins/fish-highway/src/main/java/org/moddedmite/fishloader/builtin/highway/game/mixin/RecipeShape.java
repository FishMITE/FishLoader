package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(net.minecraft.ShapedRecipes.class)
abstract class RecipeShape implements NativeRecipes.Shape {
    @Shadow private int recipeWidth;
    public int highway$width() { return recipeWidth; }
}
