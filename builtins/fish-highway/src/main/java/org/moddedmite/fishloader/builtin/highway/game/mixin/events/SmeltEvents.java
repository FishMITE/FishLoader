package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(SlotFurnace.class)
public abstract class SmeltEvents {
    @Inject(method="onPickupFromSlot", at=@At("RETURN"))
    private void fish$smelt(EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        if (!player.worldObj.isRemote) EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(player,stack.copy()));
    }
}
