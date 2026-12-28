package net.neoforged.neoforge.common.extensions;

import net.minecraft.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.capabilities.ItemCapability;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public interface IItemStackExtension {
    /** Keep explicit overrides and removals while switching to the new item's defaults. */
    default void changeItemPreservingComponents(net.minecraft.Item item) {
        var holder = (net.minecraft.core.component.MutableDataComponentHolder) this;
        var patch = holder.getComponentsPatch();
        ((ItemStack)(Object)this).itemID = item.itemID;
        holder.applyComponents(patch);
    }

    default int getEnchantmentLevel(HolderLookup.Provider registries, Identifier id) {
        return EnchantmentHelper.getLevel(registries, (ItemStack)(Object)this, id);
    }

    default java.util.Map<Identifier, Integer> getAllEnchantments(HolderLookup.Provider registries) {
        return EnchantmentHelper.getAllLevels(registries, (ItemStack)(Object)this);
    }

    default int getEnchantmentLevel(net.minecraft.Enchantment enchantment) {
        return net.minecraft.EnchantmentHelper.getEnchantmentLevel(enchantment, (ItemStack)(Object)this);
    }
    default java.util.Map<net.minecraft.Enchantment,Integer> getAllEnchantments() {
        var levels = new java.util.LinkedHashMap<net.minecraft.Enchantment,Integer>();
        for (var enchantment : net.minecraft.Enchantment.enchantmentsList) {
            if (enchantment == null) continue;
            int level = getEnchantmentLevel(enchantment);
            if (level > 0) levels.put(enchantment,level);
        }
        return java.util.Collections.unmodifiableMap(levels);
    }

    default boolean canEquip(EquipmentSlot slot, net.minecraft.EntityLivingBase entity) {
        var stack = (ItemStack)(Object)this;
        return stack.stackSize > 0 && slot != null && stack.getItem() instanceof IItemExtension item
                && item.canEquip(stack, slot, entity);
    }
    default ItemAttributeModifiers getEquipmentModifiers() {
        var stack = (ItemStack)(Object)this;
        if (stack.stackSize <= 0 || !(stack.getItem() instanceof IItemExtension item)) return ItemAttributeModifiers.EMPTY;
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.ItemAttributeModifierEvent(stack, item.getDefaultAttributeModifiers(stack))).build();
    }

    default <T, C> T getCapability(ItemCapability<T, C> capability, C context) {
        return capability.getCapability((ItemStack) (Object) this, context);
    }

    default <T> T getCapability(ItemCapability<T, Void> capability) {
        return capability.getCapability((ItemStack) (Object) this, null);
    }

    default boolean canPerformAction(net.neoforged.neoforge.common.ItemAbility action) {
        ItemStack stack = (ItemStack) (Object) this;
        if (action == null || stack.stackSize <= 0 || stack.itemID < 0
                || stack.itemID >= net.minecraft.Item.itemsList.length) return false;
        return stack.getItem() instanceof IItemExtension item && item.canPerformAction(stack, action);
    }
}
