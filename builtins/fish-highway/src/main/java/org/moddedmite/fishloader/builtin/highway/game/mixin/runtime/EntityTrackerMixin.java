package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentNetwork;
import net.minecraft.Entity;
import net.minecraft.EntityTracker;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.network.EntitySpawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntityTracker.class)
public abstract class EntityTrackerMixin implements AttachmentNetwork.Tracking {
    @org.spongepowered.asm.mixin.Shadow private net.minecraft.IntHashMap trackedEntityIDs;

    public boolean highway$tracks(Entity entity, net.minecraft.ServerPlayer player) {
        var entry = (net.minecraft.EntityTrackerEntry) trackedEntityIDs.lookup(entity.entityId);
        return entry != null && entry.myEntity == entity && entry.trackingPlayers.contains(player);
    }

    @Inject(method = "func_85172_a", at = @At("HEAD"))
    private void highway$initial(net.minecraft.ServerPlayer player, net.minecraft.Chunk chunk, CallbackInfo ci) {
        AttachmentNetwork.snapshot(player, chunk);
        for (Object tile : chunk.chunkTileEntityMap.values()) AttachmentNetwork.snapshot(player, tile);
    }

    @Inject(method = "addEntityToTracker(Lnet/minecraft/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void highway$track(Entity entity, CallbackInfo callback) {
        if (!EntitySpawn.handles(entity)) return;
        var type = EntityBindings.factory(entity.getClass());
        ((EntityTracker) (Object) this).addEntityToTracker(entity, type.clientTrackingRange() * 16,
                type.updateInterval(), true);
        callback.cancel();
    }

    @ModifyVariable(method = "addEntityToTracker(Lnet/minecraft/Entity;IIZ)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int highway$range(int original, Entity entity, int range, int interval, boolean velocity) {
        var type = EntityBindings.factory(entity.getClass());
        return type == null ? original : type.clientTrackingRange() * 16;
    }

    @ModifyVariable(method = "addEntityToTracker(Lnet/minecraft/Entity;IIZ)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int highway$interval(int original, Entity entity, int range, int interval, boolean velocity) {
        var type = EntityBindings.factory(entity.getClass());
        return type == null ? original : type.updateInterval();
    }
}
