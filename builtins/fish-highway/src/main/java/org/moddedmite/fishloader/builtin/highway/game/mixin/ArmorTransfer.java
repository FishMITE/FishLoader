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

    @Inject(method="transferStackInSlot", at=@At("HEAD"), cancellable=true)
    private void highway$quickEquip(EntityPlayer player, int index, CallbackInfoReturnable<ItemStack> ci) {
        var menu = (ContainerPlayer)(Object)this;
        if (index < 9 || index >= menu.inventorySlots.size()) return;
        var from = (Slot)menu.inventorySlots.get(index);
        var stack = from.getStack();
        if (stack == null || !from.canTakeStack(player)) return;
        var equipment = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        if (equipment == null || equipment.slot().index() == 0 || player.hasCurse(Curse.cannot_wear_armor, true)) return;
        var to = (Slot)menu.inventorySlots.get(9 - equipment.slot().index());
        if (to.getHasStack() || !to.isItemValid(stack)) return;
        var old = stack.copy();
        to.putStack(stack.splitStack(1));
        if (stack.stackSize == 0) from.putStack(null);
        else from.onSlotChanged();
        from.onPickupFromSlot(player, stack);
        ci.setReturnValue(old);
    }
}
