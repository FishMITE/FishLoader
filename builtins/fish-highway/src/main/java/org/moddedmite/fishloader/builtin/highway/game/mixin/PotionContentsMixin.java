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
            if (org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.nativeValues(stack).has(DataComponents.POTION_CONTENTS))
                ci.setReturnValue(java.util.List.of());
        } else if (!contents.isBase(stack.getItemSubtype())) ci.setReturnValue(contents.effects());
    }

    @Inject(method="getColorFromItemStack", at=@At("HEAD"), cancellable=true)
    private void highway$color(ItemStack stack, int pass, CallbackInfoReturnable<Integer> ci) {
        if (pass != 0) return;
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) {
            if (org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.nativeValues(stack).has(DataComponents.POTION_CONTENTS))
                ci.setReturnValue(PotionHelper.calcPotionLiquidColor(java.util.List.of()));
        } else if (!contents.isBase(stack.getItemSubtype())) ci.setReturnValue(contents.color());
    }

    @Inject(method="isBottleOfWater", at=@At("HEAD"), cancellable=true)
    private static void highway$water(ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        if (stack == null || stack.getItem() != Item.potion) return;
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        ci.setReturnValue(contents != null && contents.isBase(0) && !ItemPotion.isSplash(stack.getItemSubtype()));
    }

    // Zero short-circuits the native display before it examines CustomPotionEffects.
    @Redirect(method={"addInformation","getItemDisplayName"}, at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;getItemSubtype()I"), require=4)
    private int highway$display(ItemStack stack) {
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        int value = contents == null ? 0 : contents.brewingValue(stack.getItemSubtype());
        return value == 0 && contents != null && !contents.customEffects().isEmpty() ? 1 : value;
    }
}
