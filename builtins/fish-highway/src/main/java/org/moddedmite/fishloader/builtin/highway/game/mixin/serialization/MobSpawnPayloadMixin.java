package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import net.minecraft.EntityLiving;
import net.minecraft.Packet24MobSpawn;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.moddedmite.fishloader.builtin.highway.game.network.SpawnPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Packet24MobSpawn.class)
public abstract class MobSpawnPayloadMixin implements SpawnPayload.MobCarrier {
    @Shadow public int type;
    @Unique private byte[] highway$complex;

    @Override public byte[] highway$complexSpawn() { return highway$complex; }
    @Override public void highway$complexSpawn(byte[] data) { highway$complex = data; }

    @Inject(method = "<init>(Lnet/minecraft/EntityLiving;)V", at = @At("RETURN"))
    private void highway$capture(EntityLiving entity, CallbackInfo callback) {
        if (entity instanceof IEntityWithComplexSpawn complex) {
            highway$complex = SpawnPayload.captureComplex(complex);
        }
    }

    @Inject(method = "readPacketData", at = @At("RETURN"))
    private void highway$read(DataInput input, CallbackInfo callback) throws IOException {
        highway$complex = SpawnPayload.readMobComplex(type, input);
    }

    @Inject(method = "writePacketData", at = @At("RETURN"))
    private void highway$write(DataOutput output, CallbackInfo callback) throws IOException {
        if (highway$complex != null) SpawnPayload.writeComplexBytes(highway$complex, output);
    }

    @Inject(method = "getPacketSize", at = @At("RETURN"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> callback) {
        if (highway$complex != null) callback.setReturnValue(callback.getReturnValue() + 2 + highway$complex.length);
    }
}
