package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.neoforged.neoforge.common.*;
import static net.neoforged.neoforge.common.ItemAbilities.*;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public interface IItemExtension {
    /** R196 reads the actual held stack for hook material, damage and drops. */
    default boolean useFishingRod(EntityPlayer player,float partial,boolean ctrl) {
        var held = player.getHeldItemStack();
        if (held == null || held.getItem() != this || !canPerformAction(held,FISHING_ROD_CAST)) return false;
        return Item.fishingRodIron.onItemRightClick(player,partial,ctrl);
    }

    default Material getFishingHookMaterial(ItemStack stack) {
        return this instanceof ItemFishingRod rod ? rod.getHookMaterial() : Material.iron;
    }
    /** The projectile and recovered item for this ammunition. */
    default ItemArrow getArrowProjectile(ItemStack stack) {
        return this instanceof ItemArrow arrow ? arrow : Item.arrowFlint;
    }

    default boolean useBow(EntityPlayer player, float partial, boolean ctrl) {
        ItemStack stack = player.getHeldItemStack();
        return stack != null && stack.getItem() == this && canPerformAction(stack, BOW_SHOOT)
                && Item.bow.onItemRightClick(player, partial, ctrl);
    }

    default void releaseBow(ItemStack stack, World world, EntityPlayer player, int remaining) {
        if (stack.getItem() == this && canPerformAction(stack, BOW_SHOOT))
            Item.bow.onPlayerStoppedUsing(stack, world, player, remaining);
    }

    default boolean isAnvilIngredient(ItemStack stack) { return false; }
    default ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) { return ItemAttributeModifiers.EMPTY; }
    default boolean canEquip(ItemStack stack, EquipmentSlot slot, EntityLivingBase entity) {
        return slot == EquipmentSlot.MAINHAND || EntityLiving.getEquipmentPosition(stack) == slot.index();
    }

    default boolean canPerformAction(ItemStack stack, ItemAbility action) {
        if (this instanceof ItemShears) return DEFAULT_SHEARS_ACTIONS.contains(action);
        return action == BOW_SHOOT && this instanceof ItemBow
                || action == ARROW_AMMO && this instanceof ItemArrow
                || action == FISHING_ROD_CAST && this instanceof ItemFishingRod
                || action == AXE_DIG && this instanceof ItemAxe
                || action == PICKAXE_DIG && this instanceof ItemPickaxe
                || action == SHOVEL_DIG && this instanceof ItemShovel
                || action == HOE_DIG && this instanceof ItemHoe
                || action == SWORD_DIG && this instanceof ItemSword;
    }

    default ToolUseResult useOn(ToolUseContext context) { return ToolUseResult.PASS; }
}
