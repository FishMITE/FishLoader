package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import org.moddedmite.fishloader.builtin.highway.game.network.EnvironmentSync;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayer.class)
public abstract class PlayerAdvancementMixin {
    @Unique private final EnvironmentSync.Sender highway$environment = new EnvironmentSync.Sender();
    @Unique private PlayerAdvancements highway$advancements;

    public PlayerAdvancements highway$advancementTracker() {
        if (highway$advancements == null) highway$advancements = new PlayerAdvancements((ServerPlayer)(Object)this);
        return highway$advancements;
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void highway$read(NBTTagCompound tag, CallbackInfo ci) { if ((Object)this instanceof ServerPlayer player) player.getAdvancements().read(tag); }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void highway$write(NBTTagCompound tag, CallbackInfo ci) { if ((Object)this instanceof ServerPlayer player) player.getAdvancements().write(tag); }

    @Inject(method = "clonePlayer", at = @At("RETURN"))
    private void highway$clone(EntityPlayer old, boolean keep, CallbackInfo ci) {
        ((org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.Carrier)this)
                .highway$worldComponents().copyFrom(old, !keep);
        if (keep) net.minecraft.world.item.ItemCooldowns.of((EntityPlayer)(Object)this).copyFrom(net.minecraft.world.item.ItemCooldowns.of(old));
        ((net.neoforged.neoforge.common.extensions.IEntityExtension)this).copyAttachmentsFrom(old, !keep);
        var tag = new NBTTagCompound();
        if (old instanceof ServerPlayer previous) previous.getAdvancements().write(tag);
        if ((Object)this instanceof ServerPlayer player) player.getAdvancements().read(tag);
    }

    @Inject(method = "onUpdate", at = @At("RETURN"))
    private void highway$inventory(CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player && player.playerNetServerHandler != null
                && player.playerNetServerHandler.netManager instanceof org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender sender) {
            if (ReloadSync.tick(player)) return;
            highway$environment.tick(player);
            player.getAdvancements().flush(packet -> {
                if (ReloadSync.progress(player.playerNetServerHandler.netManager, packet.data)) return;
                if (!sender.highway$sendBuiltin(packet.channel, packet.data)) player.sendPacket(packet);
            });
        }
    }
}
