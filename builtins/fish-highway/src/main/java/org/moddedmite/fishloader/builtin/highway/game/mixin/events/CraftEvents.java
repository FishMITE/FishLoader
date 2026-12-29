package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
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

    @Redirect(method="onPickupFromSlot", at=@At(value="INVOKE", target="Lnet/minecraft/Item;hasContainerItem()Z"))
    private boolean highway$remainder(Item item, @Local(index=6) ItemStack input, @Share("remainder") LocalRef<ItemStack> result) {
        var stack = ((net.neoforged.neoforge.common.extensions.IItemExtension)item).getCraftingRemainder(input);
        result.set(stack);
        return stack != null && stack.stackSize > 0;
    }

    @Redirect(method="onPickupFromSlot", at=@At(value="NEW", target="(Lnet/minecraft/Item;)Lnet/minecraft/ItemStack;"))
    private ItemStack highway$container(Item item, @Share("remainder") LocalRef<ItemStack> result) {
        return result.get();
    }
}
