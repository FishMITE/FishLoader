package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Minecraft.class)
public abstract class ClientUseMixin {
    @Shadow public RaycastCollision objectMouseOver;

    @Redirect(method="clickMouse",at=@At(value="INVOKE",ordinal=2,
            target="Lnet/minecraft/EntityClientPlayerMP;sendPacket(Lnet/minecraft/Packet;)V"))
    private void highway$use(EntityClientPlayerMP player,Packet packet) {
        if (player.worldObj.provider instanceof Dimensions.Provider && objectMouseOver!=null && objectMouseOver.isBlock()
                && packet instanceof Packet81RightClick use) {
            PayloadSession.of(player.sendQueue.getNetManager()).useBlock(player,objectMouseOver,use.ctrl_is_down);
        } else player.sendPacket(packet);
    }
}
