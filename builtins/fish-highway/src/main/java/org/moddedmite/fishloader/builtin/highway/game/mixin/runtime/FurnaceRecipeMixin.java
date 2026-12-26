package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.ItemStack;
import net.minecraft.TileEntityFurnace;
import org.moddedmite.fishloader.builtin.highway.game.CraftingPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityFurnace.class)
public abstract class FurnaceRecipeMixin {
    @Shadow public abstract ItemStack getInputItemStack();
    @Shadow public abstract ItemStack getOutputItemStack();
    @Shadow public abstract int getInventoryStackLimit();

    @ModifyReturnValue(method = "getHeatLevelRequired", at = @At("RETURN"))
    private static int highway$minimumHeat(int original, int slot) {
        return CraftingPacks.requiredHeat(slot, original);
    }

    // R196 only checks that at least one item fits, even when the recipe produces more.
    @ModifyReturnValue(method = "canSmelt", at = @At("RETURN"))
    private boolean highway$checkOutputSpace(boolean allowed) {
        return allowed && CraftingPacks.fits(getInputItemStack(), getOutputItemStack(), getInventoryStackLimit());
    }
}
