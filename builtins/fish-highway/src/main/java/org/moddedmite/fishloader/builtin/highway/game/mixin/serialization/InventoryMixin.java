package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.spongepowered.asm.mixin.injection.Redirect;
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
    private void highway$beforeReplacingSlots(NBTTagList stacks, CallbackInfo ci,
            @Share("decoded") LocalRef<ItemStack[]> decoded) {
        decoded.set(ItemStackSerialization.validateInventory(stacks));
    }

    @Redirect(method = "readFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;loadItemStackFromNBT(Lnet/minecraft/NBTTagCompound;)Lnet/minecraft/ItemStack;"))
    private ItemStack highway$decodedStack(NBTTagCompound tag, @Local(index = 2) int index,
            @Share("decoded") LocalRef<ItemStack[]> decoded) {
        return decoded.get()[index];
    }
}
