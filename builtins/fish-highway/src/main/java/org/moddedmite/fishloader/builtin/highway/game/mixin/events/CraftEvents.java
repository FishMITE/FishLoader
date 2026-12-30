package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.minecraft.world.item.crafting.CraftingPlan;
import org.moddedmite.fishloader.builtin.highway.game.network.CraftingSession;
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

    @Inject(method="onPickupFromSlot",at=@At("HEAD"))
    private void highway$snapshot(EntityPlayer player, ItemStack output, CallbackInfo ci,
            @Share("leftovers") LocalRef<ItemStack[]> leftovers) {
        var values = new ItemStack[craftMatrix.getSizeInventory()];
        var plan = CraftingSession.pickup((SlotCrafting)(Object)this);
        for (int i=0;i<values.length;i++)
            values[i] = plan != null ? plan.remainingItem(i)
                    : CraftingPlan.remainder(craftMatrix.getStackInSlot(i),output,
                            craftMatrix instanceof InventoryCrafting grid && grid.getEventHandler() instanceof MITEContainerCrafting menu && menu.current_crafting_result != null
                                    ? menu.current_crafting_result.recipe : null);
        leftovers.set(values);
    }

    @Redirect(method="onPickupFromSlot", at=@At(value="INVOKE", target="Lnet/minecraft/Item;hasContainerItem()Z"))
    private boolean highway$remainder(Item item, @Local(index=5) int index, @Local(index=6) ItemStack input,
            @Local(argsOnly=true) EntityPlayer player, @Share("leftovers") LocalRef<ItemStack[]> leftovers) {
        // The plan already decided whether this recipe returns a container. R196's later
        // class comparison would discard unrelated mod items and the original signed book.
        if (item.itemID == Block.workbench.blockID) return false;
        var remainder = leftovers.get()[index];
        if (remainder == null) return false;
        if (item.doesContainerItemLeaveCraftingGrid(input)) player.inventory.addItemStackToInventory(remainder);
        if (remainder.stackSize > 0) {
            if (craftMatrix.getStackInSlot(index) == null && remainder.stackSize <= craftMatrix.getInventoryStackLimit()
                    && remainder.stackSize <= remainder.getMaxStackSize())
                craftMatrix.setInventorySlotContents(index, remainder);
            else player.dropPlayerItem(remainder);
        }
        return false;
    }
}
