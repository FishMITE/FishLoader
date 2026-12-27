package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.neoforged.neoforge.common.*;
import static net.neoforged.neoforge.common.ItemAbilities.*;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public interface IItemExtension {
    default ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) { return ItemAttributeModifiers.EMPTY; }
    default boolean canEquip(ItemStack stack, EquipmentSlot slot, EntityLivingBase entity) {
        return slot == EquipmentSlot.MAINHAND || EntityLiving.getEquipmentPosition(stack) == slot.index();
    }

    default boolean canPerformAction(ItemStack stack, ItemAbility action) {
        if (this instanceof ItemShears) return DEFAULT_SHEARS_ACTIONS.contains(action);
        return action == AXE_DIG && this instanceof ItemAxe
                || action == PICKAXE_DIG && this instanceof ItemPickaxe
                || action == SHOVEL_DIG && this instanceof ItemShovel
                || action == HOE_DIG && this instanceof ItemHoe
                || action == SWORD_DIG && this instanceof ItemSword;
    }

    default ToolUseResult useOn(ToolUseContext context) { return ToolUseResult.PASS; }
}
