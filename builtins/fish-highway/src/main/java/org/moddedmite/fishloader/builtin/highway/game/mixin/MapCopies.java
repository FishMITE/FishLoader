package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipesMapCloning.class)
abstract class MapCopies {
    @Inject(method="getCraftingResult", at=@At("RETURN"))
    private void highway$markers(InventoryCrafting grid, CallbackInfoReturnable<CraftingResult> ci) {
        var result = ci.getReturnValue();
        if (result == null || result.item_stack == null) return;
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            var source = grid.getStackInSlot(i);
            if (source == null || source.getItem() != Item.map) continue;
            result.item_stack = source.copy().setStackSize(result.item_stack.stackSize);
            return;
        }
    }
}
