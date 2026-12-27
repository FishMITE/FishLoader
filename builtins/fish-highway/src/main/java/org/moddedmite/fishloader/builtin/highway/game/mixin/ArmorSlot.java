package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.minecraft.world.entity.EquipmentSlot;

@Mixin(targets="net.minecraft.SlotArmor")
abstract class ArmorSlot {
    @Shadow @Final int armorType;
    @Shadow @Final ContainerPlayer parent;

    @Inject(method="isItemValid", at=@At(value="INVOKE", target="Lnet/minecraft/ItemStack;getItem()Lnet/minecraft/Item;", ordinal=0), cancellable=true)
    private void fish$equip(ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        ci.setReturnValue(((IItemStackExtension)(Object)stack).canEquip(EquipmentSlot.fromArmorType(armorType), parent.player));
    }
}
