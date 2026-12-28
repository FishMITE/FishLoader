package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryPlayer.class)
public abstract class InventoryAdvancementMixin {
    @Shadow public EntityPlayer player;

    // A pickup can be consumed before the next player tick. Check the actual slots after insertion.
    @Inject(method = "addItemStackToInventory", at = @At("RETURN"))
    private void highway$pickup(ItemStack stack, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && player != null) AdvancementPacks.scan(player);
    }
}
