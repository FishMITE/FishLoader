package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import org.moddedmite.fishloader.builtin.highway.game.crafting.BrewingBatch;
import net.neoforged.neoforge.event.brewing.*;

@Mixin(targets="net.minecraft.SlotBrewingStandPotion")
public abstract class BrewBottles {
    @Inject(method="isItemValid",at=@At("RETURN"),cancellable=true)
    private void fish$bottle(ItemStack stack,CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ() && ((Slot)(Object)this).getContainer() instanceof BrewingBatch.Menu menu
                && menu.fish$accepts(stack,false)) ci.setReturnValue(true);
    }
    @Inject(method="onPickupFromSlot",at=@At("HEAD"))
    private void fish$take(EntityPlayer player,ItemStack stack,CallbackInfo ci) {
        var slot = (Slot)(Object)this;
        if (!player.worldObj.isRemote && stack != null && slot.inventory instanceof BrewingBatch.Stand stand
                && stand.fish$claim(slot.slotNumber,stack)) {
            var copy = stack.copy();
            copy.stackSize = 1;
            if (player instanceof ServerPlayer server) {
                var potion = copy.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
                if (potion != null) net.minecraft.advancements.triggers.CriteriaTriggers.BREWED_POTION.trigger(server, potion);
            }
            EVENT_BUS.post(new PlayerBrewedPotionEvent(player,copy));
        }
    }
}
