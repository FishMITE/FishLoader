package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.Packet91PlayerStat;
import net.minecraft.Packet93WorldAchievement;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Packet91PlayerStat.class, Packet93WorldAchievement.class})
public abstract class NetworkStatMixin {
    // Packet91 selects the width of the next value from the local StatBase.
    @ModifyExpressionValue(method = "readPacketData", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/io/DataInput;readInt()I"))
    private int highway$stat(int wire) {
        return RegistryConnection.ids().stat(wire);
    }
}
