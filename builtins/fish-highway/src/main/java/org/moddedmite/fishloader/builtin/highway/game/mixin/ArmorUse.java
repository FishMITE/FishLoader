package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.minecraft.world.entity.EquipmentSlot;

@Mixin(ItemArmor.class)
abstract class ArmorUse {
    @Inject(method="onItemRightClick", at=@At(value="INVOKE", target="Lnet/minecraft/EntityLiving;getEquipmentPosition(Lnet/minecraft/ItemStack;)I"), cancellable=true)
    private void fish$equip(EntityPlayer player, float partial, boolean ctrl, CallbackInfoReturnable<Boolean> ci) {
        var stack = player.getHeldItemStack();
        if (stack == null || !((IItemStackExtension)(Object)stack).canEquip(
                EquipmentSlot.fromArmorType(((ItemArmor)(Object)this).armorType), player)) ci.setReturnValue(false);
    }
}
