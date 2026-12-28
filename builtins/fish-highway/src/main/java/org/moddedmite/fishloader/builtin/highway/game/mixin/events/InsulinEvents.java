package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import org.moddedmite.fishloader.builtin.highway.game.events.MetabolismEvent;
import org.moddedmite.fishloader.builtin.highway.game.events.MetabolismEvent.Change;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(EntityPlayer.class)
public abstract class InsulinEvents {
    @WrapMethod(method="setInsulinResistance")
    private void fish$insulin(int value, Operation<Void> original) {
        var player = (EntityPlayer)(Object)this;
        if (player.worldObj != null && !player.worldObj.isRemote) {
            var event = EVENT_BUS.post(new Change(player, Change.Stat.INSULIN_RESISTANCE, player.getInsulinResistance(), value));
            if (event.isCanceled()) return;
            value = event.getValue();
        }
        original.call(value);
    }
}
