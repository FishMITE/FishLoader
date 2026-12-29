package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import org.moddedmite.fishloader.builtin.highway.game.events.MetabolismEvent;
import org.moddedmite.fishloader.builtin.highway.game.events.MetabolismEvent.Change;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(FoodStats.class)
public abstract class FoodEvents {
    @Shadow private EntityPlayer player;

    @WrapMethod(method="addHungerServerSide")
    private void fish$hunger(float amount, Operation<Void> original) {
        if (player.worldObj.isRemote) {
            original.call(amount);
            return;
        }
        if (Placement.capturing(player.worldObj)) {
            Placement.afterCommit(player.worldObj, () -> ((FoodStats)(Object)this).addHungerServerSide(amount));
            return;
        }
        var event = EVENT_BUS.post(new MetabolismEvent.Hunger(player, amount));
        if (!event.isCanceled()) original.call(event.getAmount());
    }

    @WrapMethod(method="setNutrition")
    private void fish$nutrition(int value, boolean limit, Operation<Void> original) {
        if (player != null && player.worldObj != null && !player.worldObj.isRemote) {
            var event = EVENT_BUS.post(new Change(player, Change.Stat.NUTRITION, ((FoodStats)(Object)this).getNutrition(), value));
            if (event.isCanceled()) return;
            value = event.getValue();
        }
        original.call(value, limit);
    }

    @WrapMethod(method="setSatiation")
    private void fish$satiation(int value, boolean limit, Operation<Void> original) {
        if (player != null && player.worldObj != null && !player.worldObj.isRemote) {
            var event = EVENT_BUS.post(new Change(player, Change.Stat.SATIATION, ((FoodStats)(Object)this).getSatiation(), value));
            if (event.isCanceled()) return;
            value = event.getValue();
        }
        original.call(value, limit);
    }
}
