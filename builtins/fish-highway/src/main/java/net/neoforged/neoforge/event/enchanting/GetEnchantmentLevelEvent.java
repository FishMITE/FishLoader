package net.neoforged.neoforge.event.enchanting;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class GetEnchantmentLevelEvent extends Event {
    private final ItemStack stack;
    private final Enchantment enchantment;
    private final int originalLevel;
    private int level;
    public GetEnchantmentLevelEvent(ItemStack stack, Enchantment enchantment, int originalLevel, int level) {
        this.stack = stack;
        this.enchantment = enchantment;
        this.originalLevel = originalLevel;
        this.level = level;
    }
    public ItemStack getStack() { return stack; }
    public Enchantment getEnchantment() { return enchantment; }
    public int getOriginalLevel() { return originalLevel; }
    public int getLevel() { return level; }
    public void setLevel(int value) { level = value; }
}
