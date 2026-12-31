package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Packet41EntityEffect;
import net.minecraft.PotionEffect;
import net.minecraft.ServerPlayer;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerEffectMixin {
    // Login, dimension changes and refreshes use the default non-blending snapshot.
    @Redirect(method = "onNewPotionEffect", at = @At(value = "NEW",
            target = "(ILnet/minecraft/PotionEffect;)Lnet/minecraft/Packet41EntityEffect;"))
    private Packet41EntityEffect highway$start(int id, PotionEffect effect) {
        var packet = new Packet41EntityEffect(id, effect);
        ((ClientboundUpdateMobEffectPacket.Access)(Object)packet).highway$startBlending();
        return packet;
    }
}
