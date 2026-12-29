package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemPotion.class)
abstract class PotionContentsMixin {
    @Inject(method="getEffects(Lnet/minecraft/ItemStack;)Ljava/util/List;", at=@At("HEAD"), cancellable=true)
    private void highway$effects(ItemStack stack, CallbackInfoReturnable<java.util.List<PotionEffect>> ci) {
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) {
            if (net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.nativeValues(stack).has(DataComponents.POTION_CONTENTS))
                ci.setReturnValue(java.util.List.of());
        } else if (!contents.isBase(stack.getItemSubtype())) ci.setReturnValue(contents.effects());
    }

    @Inject(method="getColorFromItemStack", at=@At("HEAD"), cancellable=true)
    private void highway$color(ItemStack stack, int pass, CallbackInfoReturnable<Integer> ci) {
        if (pass != 0) return;
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) {
            if (net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.nativeValues(stack).has(DataComponents.POTION_CONTENTS))
                ci.setReturnValue(PotionHelper.calcPotionLiquidColor(java.util.List.of()));
        } else if (!contents.isBase(stack.getItemSubtype())) ci.setReturnValue(contents.customColor().orElseGet(
                () -> PotionHelper.calcPotionLiquidColor(contents.effects())));
    }
}
