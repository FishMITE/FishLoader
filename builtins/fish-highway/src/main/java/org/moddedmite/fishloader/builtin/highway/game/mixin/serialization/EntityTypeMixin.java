package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.Entity;
import net.minecraft.NBTTagCompound;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import org.moddedmite.fishloader.builtin.highway.game.serialization.EntityTypeSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Entity.class)
public abstract class EntityTypeMixin {
    @ModifyArg(method = {"writeToNBTOptional", "writeMountToNBT"}, index = 1, require = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/NBTTagCompound;setString(Ljava/lang/String;Ljava/lang/String;)V"))
    private String highway$saveType(String original) {
        return EntityTypeSerialization.name((Entity) (Object) this);
    }

    // R196 copies ordinary fields through a temporary NBT compound.
    @ModifyArg(method = "copyDataFrom", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Entity;readFromNBT(Lnet/minecraft/NBTTagCompound;)V"))
    private NBTTagCompound highway$omitAttachments(NBTTagCompound tag) {
        tag.removeTag(AttachmentHolder.ATTACHMENTS_NBT_KEY);
        tag.removeTag("HighwayComponents");
        return tag;
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "copyDataFrom", at = @At("RETURN"))
    private void highway$copyAttachments(Entity from, boolean keep,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ((org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.Carrier)this)
                .highway$worldComponents().copyFrom(from, false);
        ((net.neoforged.neoforge.common.extensions.IEntityExtension)this).copyAttachmentsFrom(from, false);
    }
}
