package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@Mixin(ItemStack.class)
public abstract class TooltipEvents {
    @Inject(method="getTooltip", at=@At("RETURN"))
    private void fish$tooltip(EntityPlayer player, boolean advanced, Slot slot,
                              CallbackInfoReturnable<java.util.List<String>> cir) {
        EVENT_BUS.post(new ItemTooltipEvent(player, (ItemStack)(Object)this, cir.getReturnValue(), advanced, slot));
    }
}
