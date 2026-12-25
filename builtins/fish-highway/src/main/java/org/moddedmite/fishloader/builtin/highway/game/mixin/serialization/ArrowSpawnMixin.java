package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.Packet23VehicleSpawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Packet23VehicleSpawn.class)
public abstract class ArrowSpawnMixin {
    @Shadow public int arrow_in_tile;
    @Shadow public int arrow_in_data;

    // Retain the two-byte payload. The low ID byte stays in place, the upper four bits share the metadata byte.
    @ModifyExpressionValue(method = "writePacketData", at = @At(value = "FIELD",
            target = "Lnet/minecraft/Packet23VehicleSpawn;arrow_in_data:I"))
    private int highway$packBlock(int meta) {
        if ((arrow_in_tile & ~4095) != 0 || (meta & ~15) != 0) {
            throw new IllegalArgumentException("Invalid embedded arrow block " + arrow_in_tile + "/" + meta);
        }
        return (arrow_in_tile >>> 8) << 4 | meta;
    }

    @Inject(method = "readPacketData", at = @At(value = "FIELD", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/Packet23VehicleSpawn;arrow_in_data:I"))
    private void highway$unpackBlock(CallbackInfo ci) {
        arrow_in_tile |= (arrow_in_data & 0xf0) << 4;
        arrow_in_data &= 15;
    }
}
