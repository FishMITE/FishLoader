package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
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

    @Redirect(method="addFoodValue",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getSatiation(Lnet/minecraft/EntityPlayer;)I"))
    private int highway$foodSatiation(Item item,EntityPlayer consumer) {
        var food=RuleScopes.meal(item,player);
        return food==null ? item.getSatiation(consumer) : food.satiation();
    }

    @Redirect(method="addFoodValue",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getNutrition()I"))
    private int highway$foodNutrition(Item item) {
        var food=RuleScopes.meal(item,player);
        return food==null ? item.getNutrition() : food.nutrition();
    }

    @Redirect(method="addFoodValue",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getInsulinResponse()I"))
    private int highway$foodInsulinResponse(Item item) {
        var food=RuleScopes.meal(item,player);
        return food==null ? item.getInsulinResponse() : food.insulin();
    }

    @Inject(method="addFoodValue", at=@At("HEAD"), cancellable=true)
    private void highway$beginMeal(Item item, CallbackInfo ci) {
        if (RuleScopes.meal(item, player) == null) return;
        var meal = RuleScopes.MEAL.get();
        if (meal.applied()) ci.cancel();
        else meal.markApplied();
    }

    @Inject(method="addFoodValue",at=@At("RETURN"))
    private void highway$consumed(Item item,CallbackInfo ci) {
        if (player instanceof ServerPlayer && RuleScopes.meal(item,player)!=null)
            ((net.neoforged.neoforge.common.extensions.IItemExtension)item)
                    .onFoodConsumed(RuleScopes.MEAL.get().stack().copy(),player);
    }
}
