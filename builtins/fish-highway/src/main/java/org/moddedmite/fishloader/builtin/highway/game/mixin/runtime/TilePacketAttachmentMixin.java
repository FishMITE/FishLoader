package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = {Packet132TileEntityData.class}, priority = 1100)
public abstract class TilePacketAttachmentMixin {
    @ModifyVariable(method = "<init>(IIIILnet/minecraft/NBTTagCompound;)V", at = @At("HEAD"), argsOnly = true)
    private static NBTTagCompound highway$stripAttachments(NBTTagCompound tag) {
        String key = net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY;
        if (tag == null || tag.getTag(key) == null && tag.getTag("NeoForgeData") == null && !tag.hasKey("HighwayComponents")) return tag;
        var copy = (NBTTagCompound) tag.copy();
        copy.removeTag(key);
        copy.removeTag("HighwayComponents");
        copy.removeTag("NeoForgeData");
        return copy;
    }
}
