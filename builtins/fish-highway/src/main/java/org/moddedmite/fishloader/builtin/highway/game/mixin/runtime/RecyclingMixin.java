package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.FurnaceRecipes;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import net.minecraft.ItemStack;
import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FurnaceRecipes.class)
abstract class RecyclingMixin {
    @ModifyReturnValue(method = "doesSmeltingRecipeExistFor", at = @At("RETURN"))
    private boolean highway$acceptScrap(boolean original, ItemStack input) {
        return input != null && ((original && !CraftingPacks.suppressed(input.itemID)) || CraftingPacks.smelt(input) != null || MiteDataMaps.recycling(input.itemID) != null);
    }

    @ModifyReturnValue(method = "getSmeltingResult", at = @At("RETURN"))
    private ItemStack highway$recycle(ItemStack original, ItemStack input, int heat) {
        var match = CraftingPacks.smelt(input);
        if (match != null) return heat == -1 || heat >= MiteRules.minimumHeat(input,match.definition().heatLevel()) ? match.result() : null;
        if (input != null && CraftingPacks.suppressed(input.itemID)) original = null;
        if (original != null || input == null) return original;
        var rule = MiteDataMaps.recycling(input.itemID);
        if (rule == null || heat != -1 && heat < MiteRules.minimumHeat(input,rule.heatLevel())) return null;
        return new ItemStack(rule.result(), rule.count());
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method="getSmeltingResult", at=@At(value="INVOKE",
            target="Lnet/minecraft/TileEntityFurnace;getHeatLevelRequired(I)I"))
    private int highway$requiredHeat(int id, ItemStack input, int heat) {
        return MiteRules.minimumHeat(input);
    }
}
