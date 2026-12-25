package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.InventoryPlayer;
import net.minecraft.NBTTagList;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryPlayer.class)
public abstract class InventoryMixin {
    @Inject(method = "readFromNBT", at = @At("HEAD"))
    private void highway$beforeReplacingSlots(NBTTagList stacks, CallbackInfo ci) {
        ItemStackSerialization.validateInventory(stacks);
    }
}
