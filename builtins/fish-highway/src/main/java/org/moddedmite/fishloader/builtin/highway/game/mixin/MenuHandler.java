package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class MenuHandler {
    @Shadow public ServerPlayer playerEntity;

    // A payment may have become invalid during a reload while the menu was open.
    @WrapOperation(method = "handleCustomPayload", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Slot;getHasStack()Z"), allow = 1)
    private boolean highway$confirmBeacon(Slot slot, Operation<Boolean> original) {
        return original.call(slot) && slot.isItemValid(slot.getStack());
    }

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
