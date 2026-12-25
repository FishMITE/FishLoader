package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.EntityArrow;
import net.minecraft.EntityFireball;
import net.minecraft.EntityFishHook;
import net.minecraft.EntityThrowable;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({EntityArrow.class, EntityThrowable.class, EntityFireball.class, EntityFishHook.class})
public abstract class ProjectileMixin {
    @Shadow(remap = false) private int inTile;

    @Redirect(method = "writeEntityToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setByte(Ljava/lang/String;B)V"))
    private void highway$writeBlock(NBTTagCompound tag, String key, byte truncated) {
        tag.setString(key, BlockSerialization.name(inTile));
    }

    // R196 masks the byte with 255 and never uses inTile again in these readers.
    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getByte(Ljava/lang/String;)B"))
    private byte highway$skipByte(NBTTagCompound tag, String key) {
        return 0;
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void highway$readBlock(NBTTagCompound tag, CallbackInfo ci) {
        inTile = BlockSerialization.readId(tag, "inTile");
    }
}
