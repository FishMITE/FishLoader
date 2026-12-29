package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(InventoryPlayer.class)
abstract class InventoryRules {
    @Inject(method="decrementAnimations", at=@At("TAIL"))
    private void highway$tick(CallbackInfo ci) {
        var inventory = (InventoryPlayer)(Object)this;
        if (!inventory.player.worldObj.isRemote) return;
        for (int slot = 0; slot < inventory.mainInventory.length + inventory.armorInventory.length; slot++) {
            var stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0)
                ((IItemStackExtension)(Object)stack).clientInventoryTick(inventory.player, slot, slot == inventory.currentItem);
        }
    }

    @Inject(method="func_70439_a", at=@At("HEAD"), cancellable=true)
    private void highway$protect(Item item, int subtype, CallbackInfo ci) {
        var inventory = (InventoryPlayer)(Object)this;
        var stack = inventory.getCurrentItemStack();
        if (stack != null && ((IItemStackExtension)(Object)stack).isNotReplaceableByPickAction(inventory.player))
            ci.cancel();
    }

    @Redirect(method="func_70439_a", at=@At(value="INVOKE", target="Lnet/minecraft/ItemStack;isEnchantable()Z"))
    private boolean highway$alreadyChecked(ItemStack previous) { return false; }
}
