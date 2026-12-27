package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class MenuHandler {
    @Shadow public ServerPlayer playerEntity;
    @Inject(method="handleCloseWindow", at=@At("HEAD"), cancellable=true)
    private void highway$close(Packet101CloseWindow packet, CallbackInfo ci) {
        if (playerEntity.openContainer.windowId != packet.windowId) ci.cancel();
    }
    @Inject(method="handleWindowClick", at=@At("HEAD"), cancellable=true)
    private void highway$click(Packet102WindowClick packet, CallbackInfo ci) {
        if (!(playerEntity.openContainer instanceof AbstractContainerMenu menu)) return;
        int slot = packet.inventorySlot;
        if (!menu.canInteractWith(playerEntity) || slot >= menu.inventorySlots.size()
                || (slot < 0 && slot != -999 && slot != -1)) {
            ci.cancel();
            playerEntity.closeScreen();
        }
    }
}
