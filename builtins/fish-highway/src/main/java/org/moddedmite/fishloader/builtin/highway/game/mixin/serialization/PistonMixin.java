package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntityPiston;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TileEntityPiston.class)
public abstract class PistonMixin {
    @Redirect(method = "writeToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setInteger(Ljava/lang/String;I)V"))
    private void highway$writeBlock(NBTTagCompound tag, String key, int slot) {
        tag.setString(key, BlockSerialization.name(slot));
    }

    @Redirect(method = "readFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getInteger(Ljava/lang/String;)I"))
    private int highway$readBlock(NBTTagCompound tag, String key) {
        return BlockSerialization.readId(tag, key);
    }
}
