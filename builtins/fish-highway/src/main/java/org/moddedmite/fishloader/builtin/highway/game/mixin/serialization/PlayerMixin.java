package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayer.class)
public abstract class PlayerMixin {
    @Inject(method = "readEntityFromNBT", at = @At("HEAD"))
    private void highway$checkInventories(NBTTagCompound tag, CallbackInfo ci) {
        // Check the second inventory before InventoryPlayer validates and replaces the first.
        ItemStackSerialization.validateInventory(tag.getTagList("EnderItems"));
    }
}
