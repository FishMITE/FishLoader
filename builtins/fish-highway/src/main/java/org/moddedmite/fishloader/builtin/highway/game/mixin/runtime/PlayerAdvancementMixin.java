package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayer.class)
public abstract class PlayerAdvancementMixin implements AdvancementPacks.Holder {
    @Unique private final AdvancementPacks.Progress highway$progress = new AdvancementPacks.Progress();
    public AdvancementPacks.Progress highway$progress() { return highway$progress; }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void highway$read(NBTTagCompound tag, CallbackInfo ci) { highway$progress.read(tag); }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void highway$write(NBTTagCompound tag, CallbackInfo ci) { highway$progress.write(tag); }

    @Inject(method = "clonePlayer", at = @At("RETURN"))
    private void highway$clone(EntityPlayer old, boolean keep, CallbackInfo ci) {
        org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage.copy(old, this, !keep);
        var tag = new NBTTagCompound();
        ((AdvancementPacks.Holder)old).highway$progress().write(tag);
        highway$progress.read(tag);
    }

    @Inject(method = "onUpdate", at = @At("RETURN"))
    private void highway$inventory(CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player && player.playerNetServerHandler != null) {
            if (ReloadSync.tick(player)) return;
            AdvancementPacks.scan(player);
            var sender = (org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender) player.playerNetServerHandler.netManager;
            highway$progress.flush(packet -> {
                if (ReloadSync.progress(player.playerNetServerHandler.netManager, packet.data)) return;
                if (!sender.highway$sendBuiltin(packet.channel, packet.data)) player.sendPacket(packet);
            });
        }
    }
}
