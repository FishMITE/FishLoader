package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = {Entity.class, TileEntity.class}, priority = 1100)
public abstract class AttachmentNbtMixin {
    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void highway$saveAttachments(NBTTagCompound tag, CallbackInfo ci) {
        AttachmentStorage.save(this, tag);
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"))
    private void highway$loadAttachments(NBTTagCompound tag, CallbackInfo ci) {
        AttachmentStorage.load(this, tag);
    }
}
