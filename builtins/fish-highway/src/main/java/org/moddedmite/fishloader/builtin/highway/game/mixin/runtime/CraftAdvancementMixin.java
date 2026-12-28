package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotCrafting.class)
public abstract class CraftAdvancementMixin implements CraftingPacks.ResultSlot {
    @Shadow public CraftingResult crafting_result;

    @Shadow protected abstract void setInitialItemStack(EntityPlayer player, MITEContainerCrafting menu);
    @Unique private Object highway$version;

    public void highway$refresh(MITEContainerCrafting menu) {
        if (highway$version != CraftingPacks.version()) setInitialItemStack(menu.player, menu);
    }

    @Inject(method = "setInitialItemStack", at = @At("RETURN"))
    private void highway$rememberVersion(EntityPlayer player, MITEContainerCrafting menu, CallbackInfo ci) {
        highway$version = CraftingPacks.version();
    }

    @Inject(method = "canTakeStack", at = @At("HEAD"), cancellable = true)
    private void highway$validateResult(EntityPlayer player, CallbackInfoReturnable<Boolean> result) {
        if (crafting_result == null || !player.onServer()) return;
        if (highway$version != CraftingPacks.version()) {
            result.setReturnValue(false);
            return;
        }
        var recipe = crafting_result.recipe;
        if (CraftingPacks.recipeId(recipe) != null && player.openContainer instanceof MITEContainerCrafting menu
                && !recipe.matches(menu.craft_matrix, player.worldObj)) result.setReturnValue(false);
    }

    @Inject(method = "onPickupFromSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/InventoryPlayer;addItemStackToInventoryOrDropIt(Lnet/minecraft/ItemStack;)V",
            ordinal = 0, shift = At.Shift.AFTER))
    private void highway$crafted(EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        if (crafting_result != null) AdvancementPacks.crafted(player, crafting_result.recipe);
    }
}
