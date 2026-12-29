package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.EntityLiving;
import net.minecraft.ItemArmor;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityLiving.class)
abstract class EquipmentPosition {
    @Inject(method="getEquipmentPosition", at=@At("HEAD"), cancellable=true)
    private static void highway$slot(ItemStack stack, CallbackInfoReturnable<Integer> ci) {
        var slot = stack.get(DataComponents.EQUIPPABLE);
        if (slot != null) ci.setReturnValue(slot.slot().index());
        else if (stack.getItem() instanceof ItemArmor && stack.has(DataComponents.MAX_STACK_SIZE))
            ci.setReturnValue(0);
    }

    @Inject(method="canWearItem", at=@At("HEAD"), cancellable=true)
    private void highway$wearable(ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        if (stack == null) return;
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        if (equipment != null) ci.setReturnValue(equipment.slot().index() > 0
                && ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack)
                        .canEquip(equipment.slot(), (EntityLiving)(Object)this));
        else if (stack.getItem() instanceof ItemArmor && stack.has(DataComponents.MAX_STACK_SIZE)) ci.setReturnValue(false);
    }
}
