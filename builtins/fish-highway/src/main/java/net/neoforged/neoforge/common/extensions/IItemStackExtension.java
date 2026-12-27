package net.neoforged.neoforge.common.extensions;

import net.minecraft.ItemStack;
import net.neoforged.neoforge.capabilities.ItemCapability;

public interface IItemStackExtension {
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
