package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import org.moddedmite.fishloader.builtin.highway.game.RegistryBootstrap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.SlotBeacon")
public abstract class BeaconPaymentMixin {
    @Inject(method = "isItemValid", at = @At("HEAD"), cancellable = true)
    private void highway$beaconPaymentTag(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack != null && RegistryBootstrap.frozen()) {
            var holder = BuiltInRegistries.ITEM.getHolder(stack.itemID).orElse(null);
            if (holder != null && holder.is(ItemTags.BEACON_PAYMENT_ITEMS)) {
                cir.setReturnValue(true);
            }
        }
    }
}
