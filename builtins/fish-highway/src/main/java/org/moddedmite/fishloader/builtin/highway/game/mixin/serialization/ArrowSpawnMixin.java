package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.Packet23VehicleSpawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

@Mixin(Packet23VehicleSpawn.class)
public abstract class ArrowSpawnMixin {
    @Shadow public int type;
    @Shadow public int throwerEntityId;

    @Redirect(method = "writePacketData", at = @At(value = "INVOKE", ordinal = 3,
            target = "Ljava/io/DataOutput;writeByte(I)V"))
    private void highway$writeBlock(DataOutput output, int id) throws IOException {
        if (id < 0 || id >= org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots.BLOCK_LIMIT) throw new IOException("Invalid embedded arrow block " + id);
        output.writeInt(id);
    }

    @Redirect(method = "readPacketData", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/io/DataInput;readUnsignedByte()I"))
    private int highway$readBlock(DataInput input) throws IOException {
        return input.readInt();
    }

    @Inject(method = "getPacketSize", at = @At("RETURN"), cancellable = true)
    private void highway$arrowSize(CallbackInfoReturnable<Integer> result) {
        if (type == 60 && throwerEntityId > 0) result.setReturnValue(result.getReturnValue() + 5);
    }
}
