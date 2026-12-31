package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import java.io.*;
import net.minecraft.*;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Packet41EntityEffect.class)
abstract class UpdateMobEffectMixin implements ClientboundUpdateMobEffectPacket.Access {
    @Shadow public int entityId;
    @Shadow public byte effectId;
    @Shadow public byte effectAmplifier;
    @Shadow public short duration;
    @Unique private ClientboundUpdateMobEffectPacket highway$data;

    public ClientboundUpdateMobEffectPacket highway$update() { return highway$data; }

    public void highway$startBlending() {
        highway$data = new ClientboundUpdateMobEffectPacket(highway$data.entityId(), highway$data.effect(),
                highway$data.amplifier(), highway$data.duration(), highway$data.flags() | 8);
    }

    @Inject(method = "<init>(ILnet/minecraft/PotionEffect;)V", at = @At("RETURN"))
    private void highway$snapshot(int id, PotionEffect effect, CallbackInfo ci) {
        highway$data = new ClientboundUpdateMobEffectPacket(id, MobEffectInstance.fromNative(effect), false);
    }

    @Inject(method = "writePacketData", at = @At("HEAD"), cancellable = true)
    private void highway$write(DataOutput out, CallbackInfo ci) throws IOException {
        highway$data.write(out);
        ci.cancel();
    }

    @Inject(method = "readPacketData", at = @At("HEAD"), cancellable = true)
    private void highway$read(DataInput in, CallbackInfo ci) throws IOException {
        highway$data = ClientboundUpdateMobEffectPacket.read(in);
        entityId = highway$data.entityId();
        effectId = (byte)highway$data.slot();
        effectAmplifier = (byte)highway$data.amplifier();
        duration = (short)Math.min(Short.MAX_VALUE, highway$data.duration());
        ci.cancel();
    }

    @Inject(method = "getPacketSize", at = @At("HEAD"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> ci) {
        if (highway$data != null) ci.setReturnValue(highway$data.size());
    }
}
