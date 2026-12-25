package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.Packet;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Packet.class)
public abstract class NetworkItemMixin {
    // Translate before constructing ItemStack: type and durability determine the remaining byte count.
    @ModifyExpressionValue(method = "readItemStack", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/io/DataInput;readShort()S"))
    private static short highway$readItem(short slot) {
        return slot < 0 ? slot : (short) RegistryConnection.ids().item(slot);
    }

    @ModifyExpressionValue(method = "writeItemStack", at = @At(value = "FIELD",
            target = "Lnet/minecraft/ItemStack;itemID:I"))
    private static int highway$writeItem(int slot) {
        return RegistryConnection.ids().outgoingItem(slot);
    }
}
