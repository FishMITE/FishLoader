package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = {Entity.class, TileEntity.class}, priority = 1100)
public abstract class AttachmentNbtMixin implements org.moddedmite.fishloader.builtin.highway.game.attachment.PersistentData {
    @org.spongepowered.asm.mixin.Unique private NBTTagCompound highway$persistent;

    public NBTTagCompound highway$persistentData() {
        if (highway$persistent == null) highway$persistent = new NBTTagCompound();
        return highway$persistent;
    }

    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void highway$saveAttachments(NBTTagCompound tag, CallbackInfo ci) {
        if (highway$persistent != null && !highway$persistent.hasNoTags())
            tag.setTag("NeoForgeData", highway$persistent.copy());
        AttachmentStorage.save(this, tag);
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"))
    private void highway$loadAttachments(NBTTagCompound tag, CallbackInfo ci) {
        highway$persistent = tag.getTag("NeoForgeData") instanceof NBTTagCompound data
                ? (NBTTagCompound)data.copy() : null;
        AttachmentStorage.load(this, tag);
    }
}
