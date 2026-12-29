package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.minecraft.world.entity.EquipmentSlot;

@Mixin(ItemArmor.class)
abstract class ArmorUse {
    @Inject(method="onItemRightClick", at=@At("HEAD"), cancellable=true)
    private void fish$equip(EntityPlayer player, float partial, boolean ctrl, CallbackInfoReturnable<Boolean> ci) {
        var stack = player.getHeldItemStack();
        if (stack != null && stack.has(net.minecraft.core.component.DataComponents.EQUIPPABLE))
            ci.setReturnValue(org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules.equip(player,player,stack));
        else if (stack != null && stack.has(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE)) ci.setReturnValue(false);
    }
}
