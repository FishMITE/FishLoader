package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.NetClientHandler;
import net.minecraft.Packet23VehicleSpawn;
import net.minecraft.WorldClient;
import org.moddedmite.fishloader.builtin.highway.game.network.EntitySpawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetClientHandler.class)
public abstract class EntitySpawnMixin {
    @Shadow private WorldClient worldClient;

    @Inject(method = "handleVehicleSpawn", at = @At("HEAD"), cancellable = true)
    private void highway$spawn(Packet23VehicleSpawn packet, CallbackInfo callback) {
        if (packet.type != EntitySpawn.CATEGORY) return;
        worldClient.addEntityToWorld(packet.entityId, EntitySpawn.create(packet, worldClient));
        callback.cancel();
    }
}
