package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.TossHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.level.gameevent.GameEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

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

    @Unique private ServerPlayer fish$viewer;

    @Inject(method="addCraftingToCrafters",at=@At("RETURN"))
    private void fish$open(ICrafting viewer, CallbackInfo ci) {
        var menu = (Container)(Object)this;
        if (!(viewer instanceof ServerPlayer player) || player.openContainer != menu || player.inventoryContainer == menu) return;
        fish$signal(GameEvent.CONTAINER_OPEN, player);
        if (player.openContainer == menu && fish$viewer != player) {
            fish$viewer = player;
            EVENT_BUS.post(new PlayerContainerEvent.Open(player, menu));
        }
    }

    @Inject(method="onContainerClosed",at=@At("HEAD"))
    private void fish$close(EntityPlayer player, CallbackInfo ci) {
        if (player instanceof ServerPlayer && player.inventoryContainer != (Object)this) fish$signal(GameEvent.CONTAINER_CLOSE,player);
    }

    @Inject(method="onContainerClosed",at=@At("RETURN"))
    private void fish$closed(EntityPlayer player, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer server) || fish$viewer != server) return;
        fish$viewer = null;
        EVENT_BUS.post(new PlayerContainerEvent.Close(server, (Container)(Object)this));
    }

    @Unique private void fish$signal(GameEvent key,EntityPlayer player) {
        var menu = (Container)(Object)this;
        if (!menu.inventorySlots.isEmpty() && menu.getSlot(0).inventory instanceof TileEntity tile) {
            key.emit(player.worldObj,new net.minecraft.core.BlockPos(tile.xCoord,tile.yCoord,tile.zCoord),player,null);
        } else key.emit(player);
    }

    @WrapOperation(method="slotClick", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;dropPlayerItem(Lnet/minecraft/ItemStack;)Lnet/minecraft/EntityItem;"))
    private EntityItem fish$dropSlot(EntityPlayer player, ItemStack stack, Operation<EntityItem> drop) {
        return TossHooks.toss(stack, () -> drop.call(player, stack));
    }

    @WrapOperation(method="handleMiddleMouseClick", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;dropPlayerItemWithRandomChoice(Lnet/minecraft/ItemStack;Z)Lnet/minecraft/EntityItem;"))
    private EntityItem fish$dropMiddleClick(EntityPlayer player, ItemStack stack, boolean random, Operation<EntityItem> drop) {
        return TossHooks.toss(stack, () -> drop.call(player, stack, random));
    }
}
