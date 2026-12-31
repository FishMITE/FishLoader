package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import java.io.*;
import net.minecraft.*;
import net.minecraft.network.VarInt;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Packet42RemoveEntityEffect.class)
abstract class RemoveMobEffectMixin {
    @Shadow public int entityId;
    @Shadow public byte effectId;
    @Inject(method = "writePacketData", at = @At("HEAD"), cancellable = true)
    private void highway$write(DataOutput out, CallbackInfo ci) throws IOException {
        VarInt.write(out, entityId);
        VarInt.write(out, effectId & 255);
        ci.cancel();
    }
    @Inject(method = "readPacketData", at = @At("HEAD"), cancellable = true)
    private void highway$read(DataInput in, CallbackInfo ci) throws IOException {
        entityId = VarInt.read(in);
        int id = VarInt.read(in);
        if (id < 0 || id > 255 || BuiltInRegistries.MOB_EFFECT.byId(id) == null) throw new IOException("Unknown effect " + id);
        effectId = (byte)id;
        ci.cancel();
    }
    @Inject(method = "getPacketSize", at = @At("HEAD"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> ci) {
        ci.setReturnValue(VarInt.getByteSize(entityId) + VarInt.getByteSize(effectId & 255));
    }
}
