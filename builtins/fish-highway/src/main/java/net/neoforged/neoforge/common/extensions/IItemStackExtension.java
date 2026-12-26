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
}
