package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.component.DataComponents;
import org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockDispenser.class)
abstract class EquipmentDispenser {
    @Inject(method="getBehaviorForItemStack", at=@At("HEAD"), cancellable=true)
    private void highway$equip(ItemStack stack, CallbackInfoReturnable<IBehaviorDispenseItem> ci) {
        if (stack != null && (stack.has(DataComponents.EQUIPPABLE) || stack.getItem() instanceof ItemArmor))
            ci.setReturnValue(EquipmentRules.DISPENSE);
    }
}
