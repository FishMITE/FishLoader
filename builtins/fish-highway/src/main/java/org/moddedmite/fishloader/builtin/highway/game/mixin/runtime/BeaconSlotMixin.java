package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.ItemStack;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.SlotBeacon")
abstract class BeaconSlotMixin {
    @ModifyReturnValue(method = "isItemValid", at = @At("RETURN"))
    private boolean highway$payment(boolean original, ItemStack stack) {
        return MiteDataMaps.beaconPayment(stack, original);
    }
}
