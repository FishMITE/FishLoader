package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import static net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP;
import net.minecraft.EntityLiving;
import net.minecraft.ItemArmor;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityLiving.class)
abstract class EquipmentPosition {
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="dropEquipment", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLiving;getCurrentItemOrArmor(I)Lnet/minecraft/ItemStack;"))
    private ItemStack highway$dropCandidate(ItemStack stack) {
        return EnchantmentHooks.hasEffect(stack, PREVENT_EQUIPMENT_DROP) ? null : stack;
    }

    // Only change the final probability comparison, leaving R196's guaranteed-drop flags intact.
    @Redirect(method="dropEquipment", at=@At(value="FIELD", ordinal=2, args="array=get",
            target="Lnet/minecraft/EntityLiving;equipmentDropChances:[F"))
    private float highway$dropChance(float[] chances, int slot) {
        return EnchantmentHooks.equipmentChance((EntityLiving)(Object)this, chances[slot]);
    }

    @Inject(method="getEquipmentPosition", at=@At("HEAD"), cancellable=true)
    private static void highway$slot(ItemStack stack, CallbackInfoReturnable<Integer> ci) {
        var slot = stack.get(DataComponents.EQUIPPABLE);
        if (slot != null) ci.setReturnValue(slot.slot().index());
        else if (highway$nativeEquipment(stack))
            ci.setReturnValue(0);
    }

    @Inject(method="canWearItem", at=@At("HEAD"), cancellable=true)
    private void highway$wearable(ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        if (stack == null) return;
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        if (equipment != null) ci.setReturnValue(equipment.slot().index() > 0
                && ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack)
                        .canEquip(equipment.slot(), (EntityLiving)(Object)this));
        else if (highway$nativeEquipment(stack)) ci.setReturnValue(false);
    }

    // R196 skips canWearItem for tools and bows.
    @Redirect(method="tryPickUpItems", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLiving;getEquipmentPosition(Lnet/minecraft/ItemStack;)I"))
    private int highway$pickupSlot(ItemStack stack) {
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        var mob = (EntityLiving)(Object)this;
        if (equipment != null && (!equipment.allows(mob) || equipment.slot().index() > 0 && !mob.canWearItem(stack)))
            return -1;
        return EntityLiving.getEquipmentPosition(stack);
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean highway$nativeEquipment(ItemStack stack) {
        return stack.getItem() instanceof ItemArmor || stack.getItem() == net.minecraft.Item.skull
                || stack.itemID == net.minecraft.Block.pumpkin.blockID;
    }
}
