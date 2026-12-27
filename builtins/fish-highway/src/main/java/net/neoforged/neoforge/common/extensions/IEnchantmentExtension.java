package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;

public interface IEnchantmentExtension {
    default boolean canApplyAtEnchantingTable(ItemStack stack) {
        return ((Enchantment)(Object)this).canEnchantItem(stack.getItem());
    }
}
