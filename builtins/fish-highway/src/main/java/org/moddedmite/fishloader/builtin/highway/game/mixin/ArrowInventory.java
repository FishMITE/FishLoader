package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryPlayer.class)
public abstract class ArrowInventory {
    // consumeArrow also calls this method, including after decrementing the last arrow.
    @Inject(method="getHotbarSlotContainArrow", at=@At("HEAD"), cancellable=true)
    private void highway$slot(CallbackInfoReturnable<Integer> result) {
        ItemStack[] slots = ((InventoryPlayer)(Object)this).mainInventory;
        for (int i = 0; i < InventoryPlayer.getHotbarSize(); i++) {
            ItemStack stack = slots[i];
            if (stack != null && stack.stackSize > 0
                    && ((IItemStackExtension)(Object)stack).canPerformAction(ItemAbilities.ARROW_AMMO)) {
                result.setReturnValue(i);
                return;
            }
        }
        result.setReturnValue(-1);
    }

    @Inject(method="getReadiedArrow", at=@At("HEAD"), cancellable=true)
    private void highway$projectile(CallbackInfoReturnable<ItemArrow> result) {
        InventoryPlayer inventory = (InventoryPlayer)(Object)this;
        int slot = inventory.getHotbarSlotContainArrow();
        if (slot < 0) { result.setReturnValue(null); return; }
        ItemStack stack = inventory.mainInventory[slot];
        result.setReturnValue(((IItemExtension)stack.getItem()).getArrowProjectile(stack));
    }
}
