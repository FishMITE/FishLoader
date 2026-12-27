package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetClientHandler.class)
public abstract class MenuClient {
    @Inject(method="handleCloseWindow", at=@At("HEAD"), cancellable=true)
    private void highway$close(Packet101CloseWindow packet, CallbackInfo ci) {
        if (Minecraft.getMinecraft().thePlayer.openContainer.windowId != packet.windowId) ci.cancel();
    }
}
