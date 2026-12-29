package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.events.DigEvents;
import org.moddedmite.fishloader.builtin.highway.game.events.TossHooks;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class MenuHandler {
    @Shadow public ServerPlayer playerEntity;

    @WrapOperation(method="handleDiggingPacket", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemInWorldManager;tryHarvestBlock(III)Z"))
    private boolean fish$finish(ItemInWorldManager manager, int x, int y, int z, Operation<Boolean> harvest) {
        return ((DigEvents)manager).highway$finish(new BlockPos(x,y,z)) && harvest.call(manager,x,y,z);
    }

    @Inject(method="handleDiggingPacket", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/WorldServer;destroyBlockInWorldPartially(IIIII)V"))
    private void fish$abort(Packet85SimpleSignal packet, CallbackInfo ci) {
        ((DigEvents)playerEntity.theItemInWorldManager).highway$abort(
                new BlockPos(packet.getBlockX(),packet.getBlockY(),packet.getBlockZ()));
    }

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

    @WrapOperation(method="handleCreativeSetSlot", at=@At(value="INVOKE",
            target="Lnet/minecraft/ServerPlayer;dropPlayerItem(Lnet/minecraft/ItemStack;)Lnet/minecraft/EntityItem;"))
    private EntityItem fish$dropCreative(ServerPlayer player, ItemStack stack, Operation<EntityItem> drop) {
        return TossHooks.toss(stack, () -> drop.call(player, stack));
    }

    @Redirect(method="handlePlayerAbilities", at=@At(value="FIELD", target="Lnet/minecraft/PlayerCapabilities;allowFlying:Z"))
    private boolean highway$flight(PlayerCapabilities abilities) {
        return ((net.neoforged.neoforge.common.extensions.IPlayerExtension)playerEntity).mayFly();
    }
}
