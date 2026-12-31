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
            target="Lnet/minecraft/EntityItem;canBePickedUpBy(Lnet/minecraft/EntityLivingBase;)Z"))
    private boolean fish$allowed(EntityItem item, EntityLivingBase target, Operation<Boolean> original, EntityPlayer player) {
        var event = EVENT_BUS.post(new ItemEntityPickupEvent.Pre(player, item));
        if (item.isDead || item.getEntityItem() == null || item.getEntityItem().stackSize <= 0) return false;
        return switch (event.canPickup()) {
            case TRUE -> true;
            case FALSE -> false;
            case DEFAULT -> original.call(item, target);
        };
    }

    @WrapOperation(method="onCollideWithPlayer", at=@At(value="INVOKE",
            target="Lnet/minecraft/InventoryPlayer;addItemStackToInventory(Lnet/minecraft/ItemStack;)Z"))
    private boolean fish$pickup(InventoryPlayer inventory, ItemStack stack, Operation<Boolean> insert, EntityPlayer player) {
        var item = (EntityItem)(Object)this;
        var old = stack.copy();
        boolean result = insert.call(inventory,stack);
        if (stack.stackSize < old.stackSize) {
            if (player instanceof ServerPlayer server)
                org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements.pickedUp(server, old, old.stackSize - stack.stackSize);
            EVENT_BUS.post(new ItemEntityPickupEvent.Post(player,item,old));
        }
        return result;
    }
}
