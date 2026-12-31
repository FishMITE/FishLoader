package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import org.moddedmite.fishloader.builtin.highway.game.network.EnvironmentSync;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayer.class)
public abstract class PlayerAdvancementMixin implements AdvancementPacks.Holder {
    @Unique private final EnvironmentSync.Sender highway$environment = new EnvironmentSync.Sender();
    @Unique private final AdvancementPacks.Progress highway$progress = new AdvancementPacks.Progress();
    public AdvancementPacks.Progress highway$progress() { return highway$progress; }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void highway$read(NBTTagCompound tag, CallbackInfo ci) { highway$progress.read(tag); }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void highway$write(NBTTagCompound tag, CallbackInfo ci) { highway$progress.write(tag); }

    @Inject(method = "clonePlayer", at = @At("RETURN"))
    private void highway$clone(EntityPlayer old, boolean keep, CallbackInfo ci) {
        ((org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.Carrier)this)
                .highway$worldComponents().copyFrom(old, !keep);
        if (keep) net.minecraft.world.item.ItemCooldowns.of((EntityPlayer)(Object)this).copyFrom(net.minecraft.world.item.ItemCooldowns.of(old));
        ((net.neoforged.neoforge.common.extensions.IEntityExtension)this).copyAttachmentsFrom(old, !keep);
        var tag = new NBTTagCompound();
        ((AdvancementPacks.Holder)old).highway$progress().write(tag);
        highway$progress.read(tag);
    }

    @Inject(method = "onUpdate", at = @At("RETURN"))
    private void highway$inventory(CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player && player.playerNetServerHandler != null
                && player.playerNetServerHandler.netManager instanceof org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender sender) {
            if (ReloadSync.tick(player)) return;
            highway$environment.tick(player);
            AdvancementPacks.scan(player);
            highway$progress.flush(packet -> {
                if (ReloadSync.progress(player.playerNetServerHandler.netManager, packet.data)) return;
                if (!sender.highway$sendBuiltin(packet.channel, packet.data)) player.sendPacket(packet);
            });
        }
    }
}
