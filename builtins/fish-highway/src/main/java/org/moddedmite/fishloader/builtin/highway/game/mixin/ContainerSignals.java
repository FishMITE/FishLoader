package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.level.gameevent.GameEvent;

@Mixin(Container.class)
public abstract class ContainerSignals {
    @Inject(method="detectAndSendChanges", at=@At("HEAD"))
    private void fish$refreshAnvil(CallbackInfo ci) {
        if ((Object)this instanceof org.moddedmite.fishloader.builtin.highway.game.menu.AnvilWork work)
            work.fish$refreshDefinitions();
    }

    @Inject(method="slotClick",at=@At("HEAD"),cancellable=true)
    private void fish$anvil(int slot,int button,int mode,boolean flag,EntityPlayer player,CallbackInfoReturnable<ItemStack> ci) {
        if (slot == 2 && (Object)this instanceof org.moddedmite.fishloader.builtin.highway.game.menu.AnvilWork work
                && (mode == 0 || mode == 2 || mode == 4)
                && !work.fish$approve(player,false)) {
            if (player instanceof ServerPlayer s && s.playerNetServerHandler != null) s.sendContainerToPlayer(player.openContainer);
            ci.setReturnValue(null);
        }
    }

    @Inject(method="addCraftingToCrafters",at=@At("RETURN"))
    private void fish$open(ICrafting viewer, CallbackInfo ci) {
        if (viewer instanceof ServerPlayer player && player.openContainer == (Object)this && player.inventoryContainer != (Object)this)
            fish$signal(GameEvent.CONTAINER_OPEN,player);
    }

    @Inject(method="onContainerClosed",at=@At("HEAD"))
    private void fish$close(EntityPlayer player, CallbackInfo ci) {
        if (player instanceof ServerPlayer && player.inventoryContainer != (Object)this) fish$signal(GameEvent.CONTAINER_CLOSE,player);
    }

    @Unique private void fish$signal(GameEvent key,EntityPlayer player) {
        var menu = (Container)(Object)this;
        if (!menu.inventorySlots.isEmpty() && menu.getSlot(0).inventory instanceof TileEntity tile) {
            key.emit(player.worldObj,new net.minecraft.core.BlockPos(tile.xCoord,tile.yCoord,tile.zCoord),player,null);
        } else key.emit(player);
    }
}
