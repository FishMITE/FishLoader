package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.common.extensions.IItemExtension;

@Mixin(SlotRepairOrEnchantConsumable.class)
public abstract class AnvilIngredient {
    @Redirect(method="isItemValid", at=@At(value="INVOKE", target="Lnet/minecraft/ItemStack;isRepairItem()Z"))
    private boolean highway$repairIngredient(ItemStack candidate) {
        var base = ((Slot)(Object)this).inventory.getStackInSlot(0);
        var materials = base == null ? null : base.get(net.minecraft.core.component.DataComponents.REPAIRABLE);
        return materials == null ? candidate.isRepairItem() : materials.matches(candidate);
    }

    @Inject(method="isItemValid",at=@At("RETURN"),cancellable=true)
    private void fish$accept(ItemStack stack,CallbackInfoReturnable<Boolean> ci) {
        if (stack != null && !net.minecraft.world.item.enchantment.EnchantmentHelper
                .definitionEntries(stack, false).levels().isEmpty()) {
            ci.setReturnValue(false);
            return;
        }
        if (!ci.getReturnValueZ() && stack != null && stack.getItem() instanceof IItemExtension ext
                && ext.isAnvilIngredient(stack)) ci.setReturnValue(true);
    }
}
