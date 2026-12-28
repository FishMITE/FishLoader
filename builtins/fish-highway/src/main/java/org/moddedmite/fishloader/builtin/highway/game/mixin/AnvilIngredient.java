package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.common.extensions.IItemExtension;

@Mixin(SlotRepairOrEnchantConsumable.class)
public abstract class AnvilIngredient {
    @Inject(method="isItemValid",at=@At("RETURN"),cancellable=true)
    private void fish$accept(ItemStack stack,CallbackInfoReturnable<Boolean> ci) {
        if (stack != null && !net.minecraft.world.item.enchantment.EnchantmentHelper
                .getDataEnchantments(stack, false).levels().isEmpty()) {
            ci.setReturnValue(false);
            return;
        }
        if (!ci.getReturnValueZ() && stack != null && stack.getItem() instanceof IItemExtension ext
                && ext.isAnvilIngredient(stack)) ci.setReturnValue(true);
    }
}
