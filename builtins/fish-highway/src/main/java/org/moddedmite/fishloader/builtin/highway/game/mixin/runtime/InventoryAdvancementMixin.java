package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryPlayer.class)
public abstract class InventoryAdvancementMixin {
    @Shadow public EntityPlayer player;

    @Unique private ItemStack[] highway$previous;

    @Inject(method = "addItemStackToInventory", at = @At("HEAD"))
    private void highway$before(ItemStack stack, CallbackInfoReturnable<Boolean> result) {
        if (!(player instanceof ServerPlayer)) return;
        highway$previous = player.inventory.mainInventory.clone();
        for (int i = 0; i < highway$previous.length; i++)
            if (highway$previous[i] != null) highway$previous[i] = highway$previous[i].copy();
    }

    @Inject(method = "addItemStackToInventory", at = @At("RETURN"))
    private void highway$after(ItemStack stack, CallbackInfoReturnable<Boolean> result) {
        var before = highway$previous;
        highway$previous = null;
        if (before == null) return;
        for (int i = 0; i < before.length; i++) {
            var current = player.inventory.mainInventory[i];
            if (current != null && (before[i] == null || before[i].stackSize != current.stackSize))
                CriteriaTriggers.INVENTORY_CHANGED.trigger((ServerPlayer)player, player.inventory, current);
        }
    }

    @Inject(method = "setInventorySlotContents", at = @At("RETURN"))
    private void highway$set(int slot, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayer server && slot >= 0 && slot < player.inventory.mainInventory.length)
            CriteriaTriggers.INVENTORY_CHANGED.trigger(server, player.inventory, player.inventory.mainInventory[slot]);
    }

    @Inject(method = "decrStackSize", at = @At("RETURN"))
    private void highway$split(int slot, int count, CallbackInfoReturnable<ItemStack> ci) {
        if (ci.getReturnValue() != null && player instanceof ServerPlayer server && slot < player.inventory.mainInventory.length)
            CriteriaTriggers.INVENTORY_CHANGED.trigger(server, player.inventory, player.inventory.mainInventory[slot]);
    }
}
