package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.AdvancementPacks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotCrafting.class)
public abstract class CraftAdvancementMixin {
    @Shadow public CraftingResult crafting_result;

    @Inject(method = "onPickupFromSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/InventoryPlayer;addItemStackToInventoryOrDropIt(Lnet/minecraft/ItemStack;)V",
            ordinal = 0, shift = At.Shift.AFTER))
    private void highway$crafted(EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        if (crafting_result != null) AdvancementPacks.crafted(player, crafting_result.recipe);
    }
}
