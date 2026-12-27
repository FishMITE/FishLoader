package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SlotCrafting.class)
public abstract class WorkbenchSlotMixin {
    @Inject(method = "canPlayerCraftItem", at = @At("RETURN"), cancellable = true)
    private void highway$requireTools(EntityPlayer player, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && ((Slot)(Object)this).getContainer() instanceof MITEContainerCrafting menu
                && !WorkbenchRules.allows(menu, menu.getRecipe())) result.setReturnValue(false);
    }
}
