package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import net.neoforged.neoforge.common.extensions.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(ServerPlayer.class)
abstract class NutrientRules {

    @Redirect(method="addNutrients",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getProtein()I"))
    private int highway$foodProtein(Item item) {
        var food=RuleScopes.meal(item,(ServerPlayer)(Object)this);
        return food==null ? item.getProtein() : food.protein();
    }

    @Redirect(method="addNutrients",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getEssentialFats()I"))
    private int highway$foodEssentialFats(Item item) {
        var food=RuleScopes.meal(item,(ServerPlayer)(Object)this);
        return food==null ? item.getEssentialFats() : food.fats();
    }

    @Redirect(method="addNutrients",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getPhytonutrients()I"))
    private int highway$foodPhytonutrients(Item item) {
        var food=RuleScopes.meal(item,(ServerPlayer)(Object)this);
        return food==null ? item.getPhytonutrients() : food.phytonutrients();
    }
}
