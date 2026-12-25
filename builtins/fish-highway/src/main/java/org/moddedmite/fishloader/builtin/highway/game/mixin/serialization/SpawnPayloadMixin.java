package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.Packet23VehicleSpawn;
import org.moddedmite.fishloader.builtin.highway.game.network.EntitySpawn;
import org.moddedmite.fishloader.builtin.highway.game.network.SpawnPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

@Mixin(Packet23VehicleSpawn.class)
public abstract class SpawnPayloadMixin implements SpawnPayload.Carrier {
    @Shadow public int type;
    @Unique private SpawnPayload highway$data = SpawnPayload.EMPTY;

    @Override public SpawnPayload highway$payload() { return highway$data; }
    @Override public void highway$payload(SpawnPayload payload) { highway$data = payload; }

    @Inject(method = "readPacketData", at = @At("RETURN"))
    private void highway$read(DataInput input, CallbackInfo callback) throws IOException {
        if (type == EntitySpawn.CATEGORY) highway$data = SpawnPayload.read(input);
    }

    @Inject(method = "writePacketData", at = @At("RETURN"))
    private void highway$write(DataOutput output, CallbackInfo callback) throws IOException {
        if (type == EntitySpawn.CATEGORY) highway$data.write(output);
    }

    @Inject(method = "getPacketSize", at = @At("RETURN"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> callback) {
        if (type == EntitySpawn.CATEGORY) callback.setReturnValue(callback.getReturnValue() + highway$data.size());
    }
}
