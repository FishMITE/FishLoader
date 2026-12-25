package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Entity;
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

    @Inject(method = "getPacketForThisEntity", at = @At("HEAD"), cancellable = true)
    private void highway$spawn(CallbackInfoReturnable<Packet> callback) {
        if (EntitySpawn.handles(myEntity)) callback.setReturnValue(EntitySpawn.packet(myEntity));
    }
}
