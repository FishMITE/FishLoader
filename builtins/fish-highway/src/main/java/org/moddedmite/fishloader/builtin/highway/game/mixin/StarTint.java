package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemFireworkCharge.class)
abstract class StarTint {
    @Inject(method="getColorFromItemStack", at=@At("HEAD"), cancellable=true)
    private void highway$emptyColors(ItemStack stack, int pass, CallbackInfoReturnable<Integer> ci) {
        if (pass != 1) return;
        var star = stack.get(net.minecraft.core.component.DataComponents.FIREWORK_EXPLOSION);
        if (star != null && star.colors().isEmpty()) ci.setReturnValue(ItemDye.dyeColors[0]);
    }
}
