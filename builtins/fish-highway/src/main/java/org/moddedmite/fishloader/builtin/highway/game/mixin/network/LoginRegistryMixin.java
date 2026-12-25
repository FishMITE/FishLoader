package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.Packet1Login;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

@Mixin(Packet1Login.class)
public abstract class LoginRegistryMixin {
    @Inject(method = "writePacketData", at = @At("HEAD"))
    private void highway$write(DataOutput out, CallbackInfo ci) throws IOException {
        RegistryLayout.local().write(out);
    }

    @Inject(method = "readPacketData", at = @At("HEAD"))
    private void highway$read(DataInput in, CallbackInfo ci) throws IOException {
        RegistryConnection.login(in);
    }

    @Inject(method = "getPacketSize", at = @At("RETURN"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> ci) {
        ci.setReturnValue(ci.getReturnValue() + RegistryLayout.local().size());
    }

    @ModifyExpressionValue(method = "readPacketData", at = @At(value = "INVOKE", ordinal = 1,
            target = "Ljava/io/DataInput;readInt()I"))
    private int highway$achievement(int id) {
        return RegistryConnection.ids().stat(id);
    }
}
