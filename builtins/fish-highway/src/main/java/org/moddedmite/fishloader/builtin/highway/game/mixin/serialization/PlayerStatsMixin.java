package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
@SuppressWarnings("unchecked")
public abstract class PlayerStatsMixin {
    @Inject(method = "readEntityFromNBT", at = @At("HEAD"))
    private void highway$validateStats(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey("stats") && !(tag.getTag("stats") instanceof NBTTagCompound)) {
            throw new RegistrySerializationException("Expected player stats compound");
        }
    }

    @Inject(method = "writeStatsToNBT", at = @At("HEAD"), cancellable = true)
    private void highway$writeStats(NBTTagCompound tag, CallbackInfo ci) {
        StatSerialization.write(tag, ((ServerPlayer) (Object) this).stats);
        ci.cancel();
    }

    @Inject(method = "readStatsFromNBT", at = @At("HEAD"), cancellable = true)
    private void highway$readStats(NBTTagCompound tag, CallbackInfo ci) {
        StatSerialization.read(tag, ((ServerPlayer) (Object) this).stats);
        ci.cancel();
    }
}
