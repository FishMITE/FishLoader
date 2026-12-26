package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Packet52MultiBlockChange;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInput;
import java.io.IOException;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;

@Mixin(Packet52MultiBlockChange.class)
public abstract class PackedChangesMixin {
    @Shadow public byte[] metadataArray;
    @Shadow public int size;

    @Inject(method = "<init>(II[SILnet/minecraft/World;)V", at = @At("RETURN"))
    private void highway$encode(int x, int z, short[] positions, int count, World world, CallbackInfo ci) {
        metadataArray = StateChanges.encode(world.getChunkFromChunkCoords(x, z), positions, count);
    }

    @Redirect(method = "readPacketData", at = @At(value = "INVOKE", ordinal = 2,
            target = "Ljava/io/DataInput;readInt()I"))
    private int highway$validateLength(DataInput input) throws IOException {
        int length = input.readInt();
        if (length != size * StateChanges.SIZE) throw new IOException("Invalid multi-block change length " + length);
        return length;
    }

    @Inject(method = "getPacketSize", at = @At("RETURN"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> result) {
        result.setReturnValue(14 + size * StateChanges.SIZE);
    }
}
