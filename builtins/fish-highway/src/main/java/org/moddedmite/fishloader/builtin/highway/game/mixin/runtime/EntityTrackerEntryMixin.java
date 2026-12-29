package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentNetwork;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.Entity;
import net.minecraft.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.minecraft.EntityTrackerEntry;
import net.minecraft.Packet;
import org.moddedmite.fishloader.builtin.highway.game.network.EntitySpawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityTrackerEntry.class)
public abstract class EntityTrackerEntryMixin {
    @Shadow public Entity myEntity;
    @Shadow public java.util.Set<ServerPlayer> trackingPlayers;

    @ModifyExpressionValue(method="tryStartWachingThis", at=@At(value="INVOKE",
            target="Ljava/util/Set;add(Ljava/lang/Object;)Z"))
    private boolean highway$added(boolean added, @Share("started") LocalBooleanRef started) {
        started.set(added);
        return added;
    }

    // Wait for the initial spawn, attachment, equipment and effect packets.
    @Inject(method="tryStartWachingThis", at=@At("RETURN"))
    private void highway$start(ServerPlayer player, CallbackInfo ci, @Share("started") LocalBooleanRef started) {
        if (started.get() && trackingPlayers.contains(player))
            EVENT_BUS.post(new PlayerEvent.StartTracking(player, myEntity));
    }

    @ModifyExpressionValue(method={"tryStartWachingThis", "removeFromWatchingList", "removePlayerFromTracker"},
            at=@At(value="INVOKE", target="Ljava/util/Set;remove(Ljava/lang/Object;)Z"), require=3)
    private boolean highway$stop(boolean removed, ServerPlayer player) {
        if (removed) EVENT_BUS.post(new PlayerEvent.StopTracking(player, myEntity));
        return removed;
    }

    // R196 discards the entire entry after queuing destruction, without removing individual watchers.
    @Inject(method="informAllAssociatedPlayersOfItemDestruction", at=@At("RETURN"))
    private void highway$destroyed(CallbackInfo ci) {
        var watchers = java.util.List.copyOf(trackingPlayers);
        trackingPlayers.clear();
        for (var player : watchers) EVENT_BUS.post(new PlayerEvent.StopTracking(player, myEntity));
    }

    // Gate new tracking before R196 can bypass the watch check via Entity.forceSpawn.
    @Inject(method = "tryStartWachingThis", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityTrackerEntry;isPlayerWatchingThisChunk(Lnet/minecraft/ServerPlayer;)Z"))
    private void highway$applied(net.minecraft.ServerPlayer player, CallbackInfo ci) {
        if (!(player.worldObj.provider instanceof Dimensions.Provider)) return;
        var chunk = myEntity.isAddedToAChunk() ? myEntity.getChunkAddedTo() : null;
        if (player.playerNetServerHandler==null || chunk==null || chunk.worldObj!=player.worldObj
                || !PayloadSession.of(player.playerNetServerHandler.netManager)
                        .hasAppliedColumn(player.dimension,chunk.xPosition,chunk.zPosition)) ci.cancel();
    }

    @Inject(method = "getPacketForThisEntity", at = @At("HEAD"), cancellable = true)
    private void highway$spawn(CallbackInfoReturnable<Packet> callback) {
        if (EntitySpawn.handles(myEntity)) callback.setReturnValue(EntitySpawn.packet(myEntity));
    }

    @Inject(method = "tryStartWachingThis", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NetServerHandler;sendPacketToPlayer(Lnet/minecraft/Packet;)V",
            shift = At.Shift.AFTER))
    private void highway$initial(net.minecraft.ServerPlayer player,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        AttachmentNetwork.snapshot(player, myEntity);
    }
}
