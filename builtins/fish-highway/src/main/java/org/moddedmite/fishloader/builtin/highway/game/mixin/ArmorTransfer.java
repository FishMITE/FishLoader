package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;

@Mixin(ContainerPlayer.class)
abstract class ArmorTransfer {
    @WrapOperation(method="transferStackInSlot", at=@At(value="INVOKE", target="Lnet/minecraft/Slot;getHasStack()Z", ordinal=1))
    private boolean fish$occupied(Slot slot, Operation<Boolean> original, @Local(index=3) ItemStack stack) {
        return original.call(slot) || !slot.isItemValid(stack);
    }
}
