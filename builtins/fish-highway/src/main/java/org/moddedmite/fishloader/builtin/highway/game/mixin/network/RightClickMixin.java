package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.Packet81RightClick;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Packet81RightClick.class)
public abstract class RightClickMixin {
    @ModifyExpressionValue(method = "writePacketData", at = @At(value = "FIELD",
            target = "Lnet/minecraft/Packet81RightClick;item_id:I"))
    private int highway$heldItem(int slot) {
        return slot <= 0 ? slot : RegistryConnection.ids().outgoingItem(slot);
    }
}
