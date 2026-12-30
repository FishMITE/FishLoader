package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Entity;
import net.minecraft.NetClientHandler;
import net.minecraft.Packet23VehicleSpawn;
import net.minecraft.Packet24MobSpawn;
import net.minecraft.WorldClient;
import org.moddedmite.fishloader.builtin.highway.game.network.EntitySpawn;
import org.moddedmite.fishloader.builtin.highway.game.network.SpawnPayload;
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

    @WrapOperation(method = "handleMobSpawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/WorldClient;addEntityToWorld(ILnet/minecraft/Entity;)V"))
    private void highway$mobComplexSpawn(WorldClient world, int id, Entity entity, Operation<Void> original,
                                         @Local(argsOnly = true) Packet24MobSpawn packet) {
        SpawnPayload.applyMobComplexSpawn(entity, packet);
        original.call(world, id, entity);
    }
}
