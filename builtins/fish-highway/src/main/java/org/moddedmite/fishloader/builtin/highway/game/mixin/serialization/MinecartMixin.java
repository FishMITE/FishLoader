package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.EntityMinecart;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntityMinecart.class)
public abstract class MinecartMixin {
    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getBoolean(Ljava/lang/String;)Z"))
    private boolean highway$hasDisplay(NBTTagCompound tag, String key) {
        if (!tag.hasKey(key) && !tag.hasKey("DisplayTile")) return false;
        if (!(tag.getTag(key) instanceof NBTTagByte flag) || (flag.data != 0 && flag.data != 1)
                || (flag.data == 1) != tag.hasKey("DisplayTile")) {
            throw new RegistrySerializationException("Inconsistent CustomDisplayTile and DisplayTile");
        }
        return flag.data == 1;
    }

    @Redirect(method = "writeEntityToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setInteger(Ljava/lang/String;I)V"))
    private void highway$writeBlock(NBTTagCompound tag, String key, int display) {
        // getDisplayTile() also returns null for invalid slots. Only slot zero means air.
        int slot = ((EntityMinecart) (Object) this).getDataWatcher().getWatchableObjectInt(20) & org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots.BLOCK_MASK;
        tag.setString(key, BlockSerialization.name(slot));
    }

    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getInteger(Ljava/lang/String;)I"))
    private int highway$readBlock(NBTTagCompound tag, String key) {
        return BlockSerialization.readId(tag, key);
    }
}
