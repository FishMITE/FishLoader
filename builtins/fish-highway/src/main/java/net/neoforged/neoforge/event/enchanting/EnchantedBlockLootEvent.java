package net.neoforged.neoforge.event.enchanting;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class EnchantedBlockLootEvent extends Event {
    private final BlockBreakInfo context;
    private final ItemStack tool;
    private int enchantmentLevel;

    public EnchantedBlockLootEvent(BlockBreakInfo context, ItemStack tool, int enchantmentLevel) {
        this.context = context;
        this.tool = tool;
        this.enchantmentLevel = enchantmentLevel;
    }
    public BlockBreakInfo getContext() { return context; }
    public ItemStack getTool() { return tool; }
    public int getEnchantmentLevel() { return enchantmentLevel; }
    public void setEnchantmentLevel(int value) { enchantmentLevel = value; }
    public Enchantment getEnchantment() { return Enchantment.fortune; }
}
