package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(SlotCrafting.class)
public abstract class CraftEvents {
    @Shadow @Final private IInventory craftMatrix;

    @Inject(method="onPickupFromSlot", at=@At(value="INVOKE", ordinal=0, shift=At.Shift.AFTER,
            target="Lnet/minecraft/InventoryPlayer;addItemStackToInventoryOrDropIt(Lnet/minecraft/ItemStack;)V"))
    private void fish$craft(EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        if (!player.worldObj.isRemote) EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player,stack.copy(),craftMatrix));
    }
}
