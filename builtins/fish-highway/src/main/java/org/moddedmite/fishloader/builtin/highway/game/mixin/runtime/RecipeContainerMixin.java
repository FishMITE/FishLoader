package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.neoforged.neoforge.common.crafting.IRecipeContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(MITEContainerCrafting.class)
abstract class RecipeContainerMixin implements IRecipeContainer {
    @Shadow public InventoryCrafting craft_matrix;
    @Shadow public IInventory craft_result;

    public InventoryCrafting getCraftMatrix() { return craft_matrix; }
    public IInventory getCraftResult() { return craft_result; }
}
