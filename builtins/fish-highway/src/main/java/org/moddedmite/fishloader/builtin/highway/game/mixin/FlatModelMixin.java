package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Item.class)
public abstract class FlatModelMixin {
    @Inject(method = "getIconFromSubtype", at = @At("HEAD"), cancellable = true)
    private void highway$item(int subtype, CallbackInfoReturnable<Icon> ci) {
        var icon = ClientModels.item((Item)(Object)this);
        if (icon != null) ci.setReturnValue(icon);
    }

    @Inject(method = "getColorFromItemStack", at = @At("HEAD"), cancellable = true)
    private void fish$tint(ItemStack stack, int pass, CallbackInfoReturnable<Integer> ci) {
        var tint = net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.ItemColors.of((Item)(Object)this);
        if (tint != null) ci.setReturnValue(tint.applyAsInt(stack, pass));
    }

    @Inject(method = "getIconFromSubtypeForRenderPass", at = @At("HEAD"), cancellable = true)
    private void highway$pass(int subtype, int pass, CallbackInfoReturnable<Icon> ci) {
        var layers = ClientModels.layers((Item)(Object)this);
        if (pass >= 0 && pass < layers.size()) ci.setReturnValue(layers.get(pass));
    }
}
