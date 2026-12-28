package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.FurnaceRecipes;
import net.minecraft.ItemStack;
import net.minecraft.TileEntityFurnace;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FurnaceRecipes.class)
abstract class RecyclingMixin {
    @ModifyReturnValue(method = "doesSmeltingRecipeExistFor", at = @At("RETURN"))
    private boolean highway$acceptScrap(boolean original, ItemStack input) {
        return original || MiteDataMaps.recycling(input.itemID) != null;
    }

    @ModifyReturnValue(method = "getSmeltingResult", at = @At("RETURN"))
    private ItemStack highway$recycle(ItemStack original, ItemStack input, int heat) {
        if (original != null || input == null) return original;
        var rule = MiteDataMaps.recycling(input.itemID);
        if (rule == null || heat != -1 && heat < TileEntityFurnace.getHeatLevelRequired(input.itemID)) return null;
        return new ItemStack(rule.result(), rule.count());
    }
}
