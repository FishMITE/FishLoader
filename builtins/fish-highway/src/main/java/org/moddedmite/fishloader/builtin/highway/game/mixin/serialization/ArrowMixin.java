package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.EntityArrow;
import net.minecraft.Item;
import net.minecraft.ItemArrow;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityArrow.class)
public abstract class ArrowMixin {
    @Shadow public ItemArrow item_arrow;

    @Inject(method = "writeEntityToNBT", at = @At("HEAD"))
    private void highway$validateArrow(NBTTagCompound tag, CallbackInfo ci) {
        if (item_arrow == null || item_arrow.itemID < 0 || item_arrow.itemID >= Item.itemsList.length
                || Item.itemsList[item_arrow.itemID] != item_arrow) {
            throw new RegistrySerializationException("Invalid arrow_item_id");
        }
    }

    @Redirect(method = "writeEntityToNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;setInteger(Ljava/lang/String;I)V"), allow = 1)
    private void highway$writeArrow(NBTTagCompound tag, String key, int slot) {
        tag.setString(key, ItemStackSerialization.name(slot));
    }

    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;getInteger(Ljava/lang/String;)I"), allow = 1)
    private int highway$readArrow(NBTTagCompound tag, String key) {
        int slot = ItemStackSerialization.readId(tag, key);
        if (!(Item.itemsList[slot] instanceof ItemArrow)) {
            throw new RegistrySerializationException("Expected an arrow in " + key + ", got " + tag.getString(key));
        }
        return slot;
    }
}
