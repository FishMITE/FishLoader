package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(SlotFurnace.class)
public abstract class SmeltEvents extends SlotCraftingBase {
    protected SmeltEvents(EntityPlayer player, IInventory inventory, int slot, int x, int y) {
        super(player, inventory, slot, x, y);
    }

    // Shift-click calls onCrafting before onPickupFromSlot and resets the counter.
    @Inject(method="onCrafting(Lnet/minecraft/ItemStack;)V", at=@At("HEAD"))
    private void fish$smelt(ItemStack stack, CallbackInfo ci) {
        if (!player.worldObj.isRemote && quantity_taken > 0)
            EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(player, stack.copy(), quantity_taken));
    }
}
