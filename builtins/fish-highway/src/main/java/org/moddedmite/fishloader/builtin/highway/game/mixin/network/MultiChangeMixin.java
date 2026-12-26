package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Chunk;
import net.minecraft.Packet97MultiBlockChange;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Packet97MultiBlockChange.class)
public abstract class MultiChangeMixin {
    @ModifyArg(method = "<init>(II[SILnet/minecraft/World;)V", index = 0, require = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/PacketComponentBytes;<init>([BLnet/minecraft/Packet;)V"))
    private byte[] highway$encode(byte[] original, @Local Chunk chunk, @Local(argsOnly = true) short[] positions,
                                  @Local(index = 4) int count) {
        return StateChanges.encode(chunk, positions, count);
    }
}
