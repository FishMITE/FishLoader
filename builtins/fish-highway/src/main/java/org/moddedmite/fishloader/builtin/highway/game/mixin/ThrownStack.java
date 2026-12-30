package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityThrowable.class)
abstract class ThrownStack {
    // R196 normally constructs an empty model item even for a thrown, dyed potion.
    @Inject(method="getItemStack", at=@At("HEAD"), cancellable=true)
    private void highway$potion(CallbackInfoReturnable<ItemStack> ci) {
        if ((Object)this instanceof EntityPotion potion) {
            var stack = potion.getDataWatcher().getWatchableObjectItemStack(8);
            if (stack != null) ci.setReturnValue(stack.copy());
        }
    }
}
