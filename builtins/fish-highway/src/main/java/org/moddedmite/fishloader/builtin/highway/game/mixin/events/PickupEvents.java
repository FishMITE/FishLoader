package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityItem.class)
public abstract class PickupEvents {
    @WrapOperation(method="onCollideWithPlayer", at=@At(value="INVOKE",
            target="Lnet/minecraft/InventoryPlayer;addItemStackToInventory(Lnet/minecraft/ItemStack;)Z"))
    private boolean fish$pickup(InventoryPlayer inventory, ItemStack stack, Operation<Boolean> insert, EntityPlayer player) {
        var item = (EntityItem)(Object)this;
        if (EVENT_BUS.post(new ItemEntityPickupEvent.Pre(player,item)).isCanceled()) return false;
        var old = stack.copy();
        boolean result = insert.call(inventory,stack);
        if (stack.stackSize < old.stackSize) EVENT_BUS.post(new ItemEntityPickupEvent.Post(player,item,old));
        return result;
    }
}
