package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.common.IShearable;
import org.moddedmite.fishloader.builtin.highway.game.item.Shearing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemShears.class)
abstract class ShearTool {
    @Inject(method = "tryEntityInteraction", at = @At("HEAD"), cancellable = true)
    private void highway$shear(Entity target, EntityPlayer player, ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        if (target instanceof IShearable) ci.setReturnValue(Shearing.attempt(target, player, stack));
    }
}
